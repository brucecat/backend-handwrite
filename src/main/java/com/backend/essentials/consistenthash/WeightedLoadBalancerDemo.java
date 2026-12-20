package com.backend.essentials.consistenthash;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 场景题：2 个节点，A 承担 30% 流量，B 承担 70%。
 * 要求：大数据量下稳定控制在该比例附近。
 *
 * 本 Demo 对比三种方案，并用 100 万请求实测误差：
 *   方案一：确定性加权区间划分（固定节点场景下比例最精确）
 *   方案二：加权一致性哈希（虚拟节点数正比于权重，支持节点增减）
 *   方案三：反馈闭环控制器（运行时消除系统性偏差，真正hold住比例）
 */
public class WeightedLoadBalancerDemo {

    // ==================== 基础设施 ====================

    /** 服务节点：名称 + 目标权重（百分比整数） */
    record Node(String name, int weight) {}

    static final Node NODE_A = new Node("A", 30);
    static final Node NODE_B = new Node("B", 70);
    static final List<Node> NODES = List.of(NODE_A, NODE_B);

    /**
     * FNV-1a 32 位哈希：比 MD5 快一个数量级，分布均匀，是路由场景的首选。
     * 注意 & 0xff：byte 有符号，必须转无符号再参与运算。
     */
    static int fnv1a(String s) {
        int h = 0x811c9dc5;
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            h ^= (b & 0xff);
            h *= 0x01000193;
        }
        return h;
    }

    // ==================== 方案一：确定性加权区间划分 ====================

    /**
     * 把 [0, 2^32) 的哈希空间按权重切成两段：A 占前 30%，B 占后 70%。
     * 只要哈希均匀，比例就是数学上精确的；误差只来自采样噪声 O(1/sqrt(N))。
     * 缺点：新增节点要重切整个区间，扩展性差。
     */
    static class WeightedRangeRouter {
        /** A 的上界，单位 1/10000，即 30% -> 3000 */
        private final int boundaryA;

        WeightedRangeRouter(int weightA) {
            this.boundaryA = weightA * 100;
        }

        Node select(String key) {
            long h = fnv1a(key) & 0xFFFFFFFFL;   // 无符号 32 位
            long p = (h * 10000L) >>> 32;        // 映射到 [0, 10000)
            return p < boundaryA ? NODE_A : NODE_B;
        }
    }

    // ==================== 方案二：加权一致性哈希 ====================

    /**
     * 核心：每个节点的虚拟节点数 = 权重 × factor。
     * A: 30 × factor 个虚拟节点，B: 70 × factor 个虚拟节点。
     * 虚拟节点越多，每个节点在环上"占的弧长"越接近其权重，大数定律保证比例收敛。
     * 附带好处：节点增减只迁移相邻区间，缓存命中率稳定。
     */
    static class WeightedConsistentHash {
        // 声明成 TreeMap 而非 SortedMap：ceilingEntry() 是 NavigableMap 新增方法，
        // SortedMap 接口里没有（正好印证上一轮讲的接口层级）
        private final TreeMap<Integer, Node> ring = new TreeMap<>();

        WeightedConsistentHash(List<Node> nodes, int factor) {
            for (Node node : nodes) {
                int replicas = node.weight() * factor;   // 权重决定虚拟节点数量
                for (int i = 0; i < replicas; i++) {
                    int h = fnv1a(node.name() + "#" + i);
                    while (ring.containsKey(h)) {
                        h = fnv1a("collision:" + h);      // 哈希冲突：线性再哈希
                    }
                    ring.put(h, node);
                }
            }
        }

        Node select(String key) {
            int h = fnv1a(key);
            Map.Entry<Integer, Node> e = ring.ceilingEntry(h);  // 找 >= h 的最小 key
            return e == null ? ring.firstEntry().getValue() : e.getValue(); // 回环
        }

        int size() { return ring.size(); }
    }

    // ==================== 方案三：反馈闭环控制器 ====================

    /**
     * 控制论思路：不再假设哈希完美或流量完全均匀，而是周期观测实际比例，
     * 用误差反向修正权重设定值。P 控制器：新权重 = 旧权重 + Kp × (目标 - 实测)。
     * Kp 是阻尼系数，太大震荡、太小收敛慢。
     */
    static class FeedbackController {
        private final double target;
        private final double kp;
        private double currentWeight;

        FeedbackController(double target, double kp, double initial) {
            this.target = target;
            this.kp = kp;
            this.currentWeight = initial;
        }

        double observeAndAdjust(double measuredA) {
            double err = target - measuredA;
            currentWeight += kp * err;
            currentWeight = Math.max(0.01, Math.min(0.99, currentWeight)); // 限幅
            return currentWeight;
        }

        double weight() { return currentWeight; }
    }

    // ==================== 主程序 ====================

    public static void main(String[] args) {
        int N = 1_000_000;
        String[] keys = new String[N];
        for (int i = 0; i < N; i++) {
            keys[i] = "user:" + i;
        }

        System.out.println("=== 方案一：确定性加权区间划分（100 万请求）===");
        WeightedRangeRouter range = new WeightedRangeRouter(30);
        long ca = 0;
        for (String k : keys) {
            if (range.select(k) == NODE_A) ca++;
        }
        double pa = ca * 100.0 / N;
        System.out.printf("A 实际占比 = %.4f%%，偏差 = %+.4f%%%n", pa, pa - 30);

        System.out.println();
        System.out.println("=== 方案二：加权一致性哈希（虚拟节点密度的影响）===");
        for (int factor : new int[]{10, 100, 1000}) {
            WeightedConsistentHash ch = new WeightedConsistentHash(NODES, factor);
            long c = 0;
            for (String k : keys) {
                if (ch.select(k) == NODE_A) c++;
            }
            double p = c * 100.0 / N;
            System.out.printf("factor=%4d, 虚拟节点=%5d, A占比=%.4f%%, 偏差=%+.4f%%%n",
                    factor, ch.size(), p, p - 30);
        }

        System.out.println();
        System.out.println("=== 方案三：反馈闭环（模拟 A 侧存在 +8% 系统性偏差）===");
        double skew = 1.08;   // 设定权重 w 时，A 实际承接 w*1.08
        FeedbackController ctrl = new FeedbackController(0.30, 0.30, 0.30);
        for (int round = 1; round <= 10; round++) {
            double setW = ctrl.weight();
            double measured = setW * skew;
            double newW = ctrl.observeAndAdjust(measured);
            System.out.printf("第%2d轮: 设定A=%6.3f%% -> 实测A=%6.3f%% -> 新设定=%6.3f%%%n",
                    round, setW * 100, measured * 100, newW * 100);
        }
    }
}

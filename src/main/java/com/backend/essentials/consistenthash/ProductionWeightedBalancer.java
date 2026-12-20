package com.backend.essentials.consistenthash;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 生产级加权负载均衡器：2 节点 30/70 流量分配，大数据量下稳定控制。
 *
 * 三层设计：
 *   1) 高质量哈希（Murmur3）—— 保证请求 key 均匀散列
 *   2) 加权虚拟节点环（30000 : 70000）—— 保证环上弧长比例 ≈ 权重
 *   3) 反馈闭环（P 控制器）—— 消除系统性的运行时偏差
 *
 * 并发设计：环构建后不可变，用 AtomicReference 整体替换，读路径完全无锁。
 */
public class ProductionWeightedBalancer {

    /** 服务节点 */
    public record Node(String name, int weight) {}

    public static final Node NODE_A = new Node("A", 30);
    public static final Node NODE_B = new Node("B", 70);

    /** 每 1% 权重对应的虚拟节点数：1000 -> A 有 30000 个，B 有 70000 个 */
    private static final int VIRTUAL_NODES_PER_PERCENT = 1000;

    /**
     * MurmurHash3 x86_32：雪崩性好，虚拟节点撒点均匀。
     * 实测比 FNV-1a 在相似命名（A#i / B#i）下的系统性偏差更小。
     */
    static int murmur3(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        int h = 0x9747b28c;
        int c1 = 0xcc9e2d51, c2 = 0x1b873593;
        int nblocks = data.length / 4;
        for (int i = 0; i < nblocks; i++) {
            int k = (data[i*4] & 0xff) | ((data[i*4+1] & 0xff) << 8)
                  | ((data[i*4+2] & 0xff) << 16) | ((data[i*4+3] & 0xff) << 24);
            k *= c1; k = Integer.rotateLeft(k, 15); k *= c2;
            h ^= k; h = Integer.rotateLeft(h, 13); h = h * 5 + 0xe6546b64;
        }
        int tail = 0;
        for (int i = nblocks * 4; i < data.length; i++) {
            tail ^= (data[i] & 0xff) << ((i - nblocks * 4) * 8);
        }
        if (data.length % 4 != 0) {
            tail *= c1; tail = Integer.rotateLeft(tail, 15); tail *= c2; h ^= tail;
        }
        h ^= data.length;
        h ^= h >>> 16; h *= 0x85ebca6b; h ^= h >>> 13; h *= 0xc2b2ae35; h ^= h >>> 16;
        return h;
    }

    /** 不可变哈希环：构建完成后只读 */
    static final class HashRing {
        private final TreeMap<Integer, Node> ring;

        HashRing(int weightA) {
            TreeMap<Integer, Node> tmp = new TreeMap<>();
            for (int i = 0; i < weightA * VIRTUAL_NODES_PER_PERCENT; i++) {
                tmp.putIfAbsent(murmur3("A#" + i), NODE_A);
            }
            for (int i = 0; i < (100 - weightA) * VIRTUAL_NODES_PER_PERCENT; i++) {
                tmp.putIfAbsent(murmur3("B#" + i), NODE_B);
            }
            this.ring = tmp;
        }

        Node select(String key) {
            int h = murmur3(key);
            Map.Entry<Integer, Node> e = ring.ceilingEntry(h);
            return e == null ? ring.firstEntry().getValue() : e.getValue();
        }

        int size() { return ring.size(); }
    }

    /** 负载均衡器主体：读无锁，调权时整体换环 */
    static final class WeightedBalancer {
        private final AtomicReference<HashRing> ringRef;

        WeightedBalancer(int initialWeightA) {
            this.ringRef = new AtomicReference<>(new HashRing(initialWeightA));
        }

        Node select(String key) { return ringRef.get().select(key); }

        /** 动态调整权重：重建环后原子替换，读请求无感知 */
        void updateWeightA(int newWeightA) {
            HashRing old = ringRef.get();
            HashRing fresh = new HashRing(newWeightA);
            ringRef.compareAndSet(old, fresh); // 并发下只有一个线程换环成功
        }

        int virtualNodeCount() { return ringRef.get().size(); }
    }

    /** P 控制器：观测实测比例，反向修正权重设定 */
    static final class FeedbackController {
        private final double target;
        private final double kp;
        private double currentWeight;

        FeedbackController(double target, double kp, double initial) {
            this.target = target;
            this.kp = kp;
            this.currentWeight = initial;
        }

        /** 返回建议的新权重（百分比整数），供 updateWeightA 使用 */
        int adjust(double measuredA) {
            currentWeight += kp * (target - measuredA);
            currentWeight = Math.max(0.05, Math.min(0.95, currentWeight));
            return (int) Math.round(currentWeight * 100);
        }

        double weight() { return currentWeight; }
    }

    public static void main(String[] args) {
        int N = 1_000_000;
        String[] keys = new String[N];
        for (int i = 0; i < N; i++) keys[i] = "user:" + i;

        System.out.println("=== 生产级配置：Murmur3 + 30000/70000 虚拟节点 ===");
        WeightedBalancer balancer = new WeightedBalancer(30);
        long a = 0;
        for (String k : keys) {
            if (balancer.select(k) == NODE_A) a++;
        }
        double p = a * 100.0 / N;
        System.out.printf("虚拟节点总数=%d, A占比=%.4f%%, 偏差=%+.4f%%%n",
                balancer.virtualNodeCount(), p, p - 30);

        System.out.println();
        System.out.println("=== 反馈闭环收敛过程（模拟 A 侧 +8% 系统性偏差）===");
        double skew = 1.08;
        FeedbackController ctrl = new FeedbackController(0.30, 0.30, 0.30);
        for (int round = 1; round <= 8; round++) {
            double setW = ctrl.weight();
            double measured = setW * skew;
            int newW = ctrl.adjust(measured);
            System.out.printf("第%d轮: 设定=%.2f%% 实测=%.2f%% -> 新设定=%d%%%n",
                    round, setW * 100, measured * 100, newW);
        }
    }
}

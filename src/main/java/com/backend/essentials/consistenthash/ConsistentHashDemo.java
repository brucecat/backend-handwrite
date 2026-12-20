package com.backend.essentials.consistenthash;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;


public final class ConsistentHashDemo<T> {
    /**
     * 图中 Selector 接口：RPC 负载均衡"选一个节点处理请求"的抽象
     */
    interface Selector {
        InetSocketAddress getNext(YrpcMessage message);
    }

    /**
     * 简化请求消息：真实框架含请求ID、接口、方法、参数，路由只看 requestId
     */
    static class YrpcMessage {
        private final String requestId;

        public YrpcMessage(String requestId) {
            this.requestId = requestId;
        }

        public String getRequestId() {
            return requestId;
        }
    }

    /**
     * 一致性哈希选择器
     */
    static class ConsistentHashSelector implements Selector {
        /**
         * 哈希环：key = 虚拟节点哈希值，value = 真实节点；TreeMap 保证 key 有序
         */
        private final SortedMap<Integer, InetSocketAddress> circle = new TreeMap<>();

        /**
         * 每个真实节点的虚拟节点数量：越多分布越均匀，但环越大
         */
        private final int virtualNodes;

        public ConsistentHashSelector(List<InetSocketAddress> nodes, int virtualNodes) {
            this.virtualNodes = virtualNodes;
            for (InetSocketAddress node : nodes) {
                // 构造器：把每个服务节点连同虚拟节点加入环
                addNode(node);
            }
        }

        /**
         * 上线节点：为它生成 virtualNodes 个虚拟节点，hash 后 put 到环上
         */
        private void addNode(InetSocketAddress node) {
            for (int i = 0; i < virtualNodes; i++) {
                // 虚拟节点名 = 真实节点 + "-" + 序号，例如 192.168.1.11:8080-0
                int hash = hash(node + "-" + i);

                // 虚拟节点的哈希位置 -> 真实节点
                circle.put(hash, node);
            }
        }

        /**
         * 下线节点：用完全相同的字符串规则算 hash 并删除，保证精确移除
         */
        private void removeNode(InetSocketAddress node) {
            for (int i = 0; i < virtualNodes; i++) {
                int hash = hash(node + "-" + i);
                circle.remove(hash);
            }
        }

        /**
         * 核心：根据请求的 key 选出处理它的真实节点
         */
        @Override
        public InetSocketAddress getNext(YrpcMessage message) {
            String key = message.getRequestId();
            if (circle.isEmpty()) {
                return null;
            }

            // 落在环上的位置
            int hash = hash(key);

            // 没有正好落在虚拟节点上，顺时针找第一个>= hash的节点
            if (!circle.containsKey(hash)) {
                SortedMap<Integer, InetSocketAddress> tailMap = circle.tailMap(hash);
                hash = tailMap.isEmpty() ? circle.firstKey() : tailMap.firstKey();
            }
            return circle.get(hash);                // 虚拟节点背后的真实节点
        }

        ;

        /**
         * 字符串 -> 32 位整数：MD5 摘要取前 4 字节，按大端序拼成 int
         */
        private int hash(String key) {
            MessageDigest md;
            try {
                md = MessageDigest.getInstance("MD5");   // JDK 必带算法
            } catch (NoSuchAlgorithmException e) {
                throw new RuntimeException(e);
            }
            byte[] bytes = md.digest(key.getBytes(StandardCharsets.UTF_8));
            int result = 0;
            for (int i = 0; i < 4; i++) {
                result <<= 8;                 // 左移 8 位，腾出最低 8 位
                result |= bytes[3 - i] & 0xFF;// 取第 3-i 字节的无符号值放进最低 8 位
            }
            return result;
        }
    }

    /**
     * 演示：3 个节点各 100 个虚拟节点，10000 个请求，观察分布与下线迁移率
     */
    public static void main(String[] args) {
        InetSocketAddress a = new InetSocketAddress("192.168.1.11", 8080);
        InetSocketAddress b = new InetSocketAddress("192.168.1.12", 8080);
        InetSocketAddress c = new InetSocketAddress("192.168.1.13", 8080);

        ConsistentHashSelector selector = new ConsistentHashSelector(List.of(a, b, c), 100);
        int total = 10000;
        Map<String, InetSocketAddress> beforeRoute = new HashMap<>();
        Map<InetSocketAddress, Integer> beforeCount = new HashMap<>();

        for (int i = 0; i < total; i++) {
            String key = "request-" + i;
            InetSocketAddress node = selector.getNext(new YrpcMessage(key));
            beforeRoute.put(key, node);
            beforeCount.merge(node, 1, Integer::sum);
        }

        selector.removeNode(c);   // C 节点下线

        Map<InetSocketAddress, Integer> afterCount = new HashMap<>();
        int migrated = 0;
        for (int i = 0; i < total; i++) {
            String key = "request-" + i;
            InetSocketAddress node = selector.getNext(new YrpcMessage(key));
            afterCount.merge(node, 1, Integer::sum);
            if (!node.equals(beforeRoute.get(key))) {
                migrated++;      // 路由发生变化 = 需要迁移的请求
            }
        }

        System.out.println("下线前: " + beforeCount);   // 三节点各约 3333
        System.out.println("下线后: " + afterCount);    // 剩两节点各约 5000
        System.out.println("迁移请求: " + migrated + "/" + total
                + " ≈ " + (migrated * 100 / total) + "%（理论约 1/3）");
    }
}

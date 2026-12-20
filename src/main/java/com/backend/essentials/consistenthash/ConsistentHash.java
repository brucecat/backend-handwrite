package com.backend.essentials.consistenthash;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * 手撕题 01：带虚拟节点的一致性哈希环。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>构造参数 {@code virtualNodes >= 1}，{@code hashFunction != null}，否则抛
 *       {@link IllegalArgumentException} / {@link NullPointerException}。</li>
 *   <li>每个物理节点生成 {@code virtualNodes} 个虚拟节点，哈希输入必须严格为
 *       {@code node.toString() + "#" + i}（i 从 0 开始），再由注入的哈希函数求值。</li>
 *   <li>{@link #addNode} 幂等：重复添加同一节点不改变环；节点为 null 抛 NPE。</li>
 *   <li>{@link #removeNode} 移除节点全部虚拟副本，存在返回 true，不存在返回 false。</li>
 *   <li>{@link #locate} 将 key 哈希后沿环顺时针查找第一个哈希值 {@code >= keyHash}
 *       的节点；如果没有则回到环首（最小哈希）。空环返回 {@link Optional#empty()}。</li>
 *   <li>哈希碰撞不得覆盖其他节点：先加入的节点优先；移除后下一节点可接管。</li>
 *   <li>{@link #size()} 返回物理节点数；{@link #virtualNodeCount()} 返回当前虚拟节点总数。</li>
 *   <li>节点与 key 不能为 null；操作应按确定性结果路由。并发要求见 README 进阶题。</li>
 * </ul>
 *
 * <h2>实现要点</h2>
 * <p>环用 {@code TreeMap<Long, List<T>>}：key 是虚拟节点哈希（注入的 {@link HashFunction}
 * 返回 64 位有符号值，TreeMap 按此自然排序，负数也参与）；value 是落在该哈希位置的
 * 物理节点列表，<b>按加入顺序</b>排列。这样既解决碰撞（同一哈希下先加入者排在列表头部，
 * 定位时取第一个），又支持移除后下一个节点自动接管（移除 A 后列表头部变成 B）。</p>
 */
public final class ConsistentHash<T> {

    /** 每个物理节点的虚拟节点数 */
    private final int virtualNodes;
    /** 注入的哈希函数 */
    private final HashFunction hashFunction;
    /** 哈希环：哈希值 -> 该位置上的物理节点列表（按加入顺序，解决碰撞） */
    private final TreeMap<Long, List<T>> ring = new TreeMap<>();
    /** 已加入的物理节点，用于幂等判断与 size()；保持加入顺序便于调试 */
    private final Map<T, Boolean> nodes = new HashMap<>();
    /** 当前虚拟节点总数（含碰撞的副本），对应 virtualNodeCount() 契约 */
    private int virtualNodeCount;

    public ConsistentHash(int virtualNodes, HashFunction hashFunction) {
        if (virtualNodes < 1) {
            throw new IllegalArgumentException("virtualNodes 必须 >= 1，实际为 " + virtualNodes);
        }
        this.hashFunction = Objects.requireNonNull(hashFunction, "hashFunction 不能为 null");
        this.virtualNodes = virtualNodes;
    }

    /** 加入物理节点及其全部虚拟副本；重复加入同一节点不改变环 */
    public void addNode(T node) {
        Objects.requireNonNull(node, "node 不能为 null");
        if (nodes.containsKey(node)) {
            return; // 幂等：已存在则直接返回
        }
        for (int i = 0; i < virtualNodes; i++) {
            // 哈希输入严格为 node.toString() + "#" + i
            long hash = hashFunction.hash(node.toString() + "#" + i);
            // 同一哈希位置追加到列表尾部：先加入的节点排在前面，碰撞时优先被选中
            ring.computeIfAbsent(hash, ignored -> new ArrayList<>()).add(node);
            virtualNodeCount++;
        }
        nodes.put(node, Boolean.TRUE);
    }

    /** 移除物理节点的全部虚拟副本；返回是否确实移除了一个已存在的节点 */
    public boolean removeNode(T node) {
        Objects.requireNonNull(node, "node 不能为 null");
        if (!nodes.containsKey(node)) {
            return false;
        }
        for (int i = 0; i < virtualNodes; i++) {
            long hash = hashFunction.hash(node.toString() + "#" + i);
            List<T> owners = ring.get(hash);
            if (owners == null) {
                continue;
            }
            owners.remove(node); // 只移除该节点在这一位置的一份副本
            if (owners.isEmpty()) {
                ring.remove(hash); // 该哈希位置无人占用，从环上删除
            }
            virtualNodeCount--;
        }
        nodes.remove(node);
        return true;
    }

    /** 定位 key：顺时针找第一个 >= keyHash 的虚拟节点；越过环尾则回环到环首 */
    public Optional<T> locate(String key) {
        Objects.requireNonNull(key, "key 不能为 null");
        if (ring.isEmpty()) {
            return Optional.empty();
        }
        long keyHash = hashFunction.hash(key);
        Map.Entry<Long, List<T>> entry = ring.ceilingEntry(keyHash);
        if (entry == null) {
            entry = ring.firstEntry(); // 超过最大哈希，回绕到环首
        }
        // 取该哈希位置列表的第一个：碰撞时先加入者优先
        return Optional.of(entry.getValue().get(0));
    }

    public int size() {
        return nodes.size();
    }

    public int virtualNodeCount() {
        return virtualNodeCount;
    }
}

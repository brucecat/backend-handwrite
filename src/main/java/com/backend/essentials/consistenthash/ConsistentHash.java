package com.backend.essentials.consistenthash;

import java.util.Optional;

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
 */
public final class ConsistentHash<T> {

    public ConsistentHash(int virtualNodes, HashFunction hashFunction) {
        throw new UnsupportedOperationException("TODO: 手撕实现 ConsistentHash 构造");
    }

    public void addNode(T node) {
        throw new UnsupportedOperationException("TODO: 手撕实现 addNode");
    }

    public boolean removeNode(T node) {
        throw new UnsupportedOperationException("TODO: 手撕实现 removeNode");
    }

    public Optional<T> locate(String key) {
        throw new UnsupportedOperationException("TODO: 手撕实现 locate");
    }

    public int size() {
        throw new UnsupportedOperationException("TODO: 手撕实现 size");
    }

    public int virtualNodeCount() {
        throw new UnsupportedOperationException("TODO: 手撕实现 virtualNodeCount");
    }
}

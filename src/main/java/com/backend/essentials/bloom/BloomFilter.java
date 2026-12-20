package com.backend.essentials.bloom;

/**
 * 手撕题 06：布隆过滤器（String 集合）。
 *
 * <h2>契约</h2>
 * <ul>
 *   <li>{@code expectedInsertions >= 1}，{@code 0 < falsePositiveProbability < 1}，
 *       否则构造抛 {@link IllegalArgumentException}。</li>
 *   <li>按公式确定位数组大小 m 与哈希函数个数 k：
 *       {@code m = ceil(-n ln p / (ln2)^2)}，{@code k = max(1, round(m / n * ln2))}。</li>
 *   <li>{@link #add}/{@link #mightContain} 对 null 抛 NPE；不允许删除（标准布隆过滤器约束）。</li>
 *   <li>判定必须满足“已添加过的值永不假阴性”；未添加值可以有小概率假阳性，实际假阳性率
 *       应接近但不超过目标数量级（测试给余量）。</li>
 *   <li>线程安全；{@link #bitSize()}、{@link #hashFunctionCount()} 返回计算出的 m、k。</li>
 *   <li>可用双重哈希构造 k 个位置：{@code h_i = (h1 + i * h2) mod m}，h2 取正奇数避免退化。</li>
 * </ul>
 */
public final class BloomFilter {

    public BloomFilter(int expectedInsertions, double falsePositiveProbability) {
        throw new UnsupportedOperationException("TODO: 手撕实现 BloomFilter 构造");
    }

    public void add(String value) {
        throw new UnsupportedOperationException("TODO: 手撕实现 BloomFilter.add");
    }

    public boolean mightContain(String value) {
        throw new UnsupportedOperationException("TODO: 手撕实现 BloomFilter.mightContain");
    }

    public int bitSize() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BloomFilter.bitSize");
    }

    public int hashFunctionCount() {
        throw new UnsupportedOperationException("TODO: 手撕实现 BloomFilter.hashFunctionCount");
    }
}

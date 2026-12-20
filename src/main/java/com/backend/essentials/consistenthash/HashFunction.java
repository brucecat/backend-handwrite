package com.backend.essentials.consistenthash;

/**
 * 一致性哈希使用的哈希函数。返回值作为 64 位有符号环坐标参与排序。
 */
@FunctionalInterface
public interface HashFunction {
    long hash(String value);
}

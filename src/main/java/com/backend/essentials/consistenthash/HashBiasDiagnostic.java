package com.backend.essentials.consistenthash;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * 诊断：为什么加权一致性哈希的实际比例偏离 30/70？
 * 方法：不采样请求，直接计算 A 在环上覆盖的弧长比例（理论占比）。
 * 关键：环按无符号 32 位计算弧长，所以用 long 存 key（hash & 0xFFFFFFFFL），
 *      否则 TreeMap<Integer> 的有符号排序会让负数区跳变，算出 >100% 的荒谬值。
 */
public class HashBiasDiagnostic {

    static int fnv1a(String s) {
        int h = 0x811c9dc5;
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            h ^= (b & 0xff);
            h *= 0x01000193;
        }
        return h;
    }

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

    interface Hasher { int hash(String s); }

    /** 直接计算 A 覆盖的弧长占整个环的比例 */
    static double coverageRatio(Hasher hasher, String nameA, String nameB, int factor) {
        TreeMap<Long, Boolean> ring = new TreeMap<>(); // true = A，key 用无符号 long
        for (int i = 0; i < 30 * factor; i++) {
            ring.putIfAbsent(hasher.hash(nameA + "#" + i) & 0xFFFFFFFFL, true);
        }
        for (int i = 0; i < 70 * factor; i++) {
            ring.putIfAbsent(hasher.hash(nameB + "#" + i) & 0xFFFFFFFFL, false);
        }

        long arcA = 0;
        Long prev = null;
        Boolean prevIsA = null;
        for (Map.Entry<Long, Boolean> e : ring.entrySet()) {
            if (prev != null && prevIsA) {
                arcA += e.getKey() - prev;
            }
            prev = e.getKey();
            prevIsA = e.getValue();
        }
        if (prevIsA) {
            arcA += (1L << 32) - prev + ring.firstKey();  // 最后一段回环
        }
        return arcA * 100.0 / (1L << 32);
    }

    public static void main(String[] args) {
        Hasher fnv = HashBiasDiagnostic::fnv1a;
        Hasher mm3 = HashBiasDiagnostic::murmur3;

        System.out.println("=== A 在环上的理论覆盖比例（目标 30%）===");
        System.out.println("哈希      命名方式                factor=100   factor=1000");
        System.out.printf("FNV-1a    A#i / B#i               %9.4f%%  %9.4f%%%n",
                coverageRatio(fnv, "A", "B", 100), coverageRatio(fnv, "A", "B", 1000));
        System.out.printf("FNV-1a    node-a#i / node-b#i     %9.4f%%  %9.4f%%%n",
                coverageRatio(fnv, "node-a", "node-b", 100), coverageRatio(fnv, "node-a", "node-b", 1000));
        System.out.printf("Murmur3   A#i / B#i               %9.4f%%  %9.4f%%%n",
                coverageRatio(mm3, "A", "B", 100), coverageRatio(mm3, "A", "B", 1000));
        System.out.printf("Murmur3   node-a#i / node-b#i     %9.4f%%  %9.4f%%%n",
                coverageRatio(mm3, "node-a", "node-b", 100), coverageRatio(mm3, "node-a", "node-b", 1000));
    }
}

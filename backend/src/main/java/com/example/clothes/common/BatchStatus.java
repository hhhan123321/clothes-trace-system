package com.example.clothes.common;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 批次状态机：与 docs/01-需求分析.md 3.2 节严格一致。
 * 所有跨状态跳转必须经过 checkTransition 校验，防止越级操作。
 */
public enum BatchStatus {
    CREATED, IN_TRANSIT, ARRIVED, SORTED, STERILIZED, IN_STOCK,
    ALLOCATED, DONATED, SCRAPPED, EXCEPTION, CLOSED, CANCELLED;

    private static final Map<BatchStatus, Set<BatchStatus>> ALLOWED = new EnumMap<>(BatchStatus.class);

    static {
        ALLOWED.put(CREATED, EnumSet.of(IN_TRANSIT, CANCELLED));
        ALLOWED.put(IN_TRANSIT, EnumSet.of(ARRIVED, EXCEPTION));
        ALLOWED.put(ARRIVED, EnumSet.of(SORTED, EXCEPTION));
        ALLOWED.put(SORTED, EnumSet.of(STERILIZED, SCRAPPED));
        ALLOWED.put(STERILIZED, EnumSet.of(IN_STOCK, SCRAPPED));
        ALLOWED.put(IN_STOCK, EnumSet.of(ALLOCATED, SCRAPPED));
        ALLOWED.put(ALLOCATED, EnumSet.of(DONATED, EXCEPTION));
        ALLOWED.put(DONATED, EnumSet.of(CLOSED));
        ALLOWED.put(EXCEPTION, EnumSet.of(IN_STOCK, SCRAPPED, CANCELLED));
        ALLOWED.put(SCRAPPED, EnumSet.noneOf(BatchStatus.class));
        ALLOWED.put(CLOSED, EnumSet.noneOf(BatchStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(BatchStatus.class));
    }

    public static void checkTransition(String from, String to) {
        BatchStatus f = fromValue(from);
        BatchStatus t = fromValue(to);
        if (!ALLOWED.getOrDefault(f, EnumSet.noneOf(BatchStatus.class)).contains(t)) {
            throw new BizException("非法状态流转：" + from + " -> " + to);
        }
    }

    public static BatchStatus fromValue(String value) {
        try {
            return BatchStatus.valueOf(value);
        } catch (Exception e) {
            throw new BizException("未知批次状态：" + value);
        }
    }
}

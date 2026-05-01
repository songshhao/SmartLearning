package com.smartlearing.smartlearning.util;
/**
 * 文件说明：字符串工具方法集合，给业务代码提供常用文本处理能力。
 */

public final class StringUtil {

    private StringUtil() {
    }

    public static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}

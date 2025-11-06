package com.my.dubbo.utils;

/**
 * @author yangyu
 * @date 2025/11/6 10:31
 */
public class StringUtils {

    /**
     * 检查字符串是否为空
     *
     * @param str 要检查的字符串
     * @return 如果字符串为空或仅包含空格，则返回true；否则返回false
     */
    public static boolean isEmpty(String str) {
        return str == null || str.trim().isEmpty();
    }
}

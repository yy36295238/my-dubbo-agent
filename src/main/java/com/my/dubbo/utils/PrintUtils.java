package com.my.dubbo.utils;

import com.my.dubbo.OpsParam;

/**
 * @author yangyu
 * @date 2025/11/7 09:41
 */
public class PrintUtils {

    public static void printLog(OpsParam param, String msg) {
        if (param.isPrintLog()) {
            System.err.println(msg);
        }
    }
}

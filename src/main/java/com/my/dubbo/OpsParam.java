package com.my.dubbo;

import java.util.Arrays;
import java.util.List;

/**
 * @Author yangyu
 * @create 2020/4/24 下午1:45
 */
public class OpsParam {

    private List<String> classNames;

    private boolean isAll = false;

    /**
     * 是否打印日志
     */
    private boolean printLog = false;

    /**
     * 自动注册模式：配合 discoveryMode 使用
     * true: 第一次调用时自动注册真实的 Dubbo 消费者
     * false: 使用 Mock 代理并记录（默认）
     */
    private boolean autoRegister = true;

    /**
     * 注册中心地址：用于泛化调用
     * 例如: zookeeper://127.0.0.1:2181
     */
    private String registryUrl = "zookeeper://10.200.15.8:2181";

    public static OpsParam parse(String ops) {
        return new OpsParam().parseParam(ops);
    }

    public OpsParam parseParam(String ops) {
        if (ops == null || ops.trim().isEmpty()) {
            System.err.println("[OpsParam] 未提供参数，使用默认配置");
            System.err.println(this);
            return this;
        }

        String[] params = ops.split("&");
        for (String param : params) {
            try {
                // 去除首尾空格
                param = param.trim();
                if (param.isEmpty()) {
                    continue;
                }

                String[] kv = param.split("=", 2); // 使用 limit=2，确保值中的 '=' 不会被分割
                if (kv.length < 1) {
                    continue;
                }

                String key = kv[0].trim();
                String val = kv.length > 1 ? kv[1].trim() : "";

                // 跳过空 key
                if (key.isEmpty()) {
                    continue;
                }

                if ("classNames".equals(key)) {
                    if (!val.isEmpty()) {
                        this.classNames = Arrays.asList(val.split(","));
                    } else {
                        System.err.println("[OpsParam] 警告：classNames 参数为空，将不使用类名白名单");
                    }
                }
                if ("isAll".equals(key)) {
                    this.isAll = Boolean.parseBoolean(val);
                }
                if ("autoRegister".equals(key)) {
                    this.autoRegister = Boolean.parseBoolean(val);
                }
                if ("registryUrl".equals(key)) {
                    if (!val.isEmpty()) {
                        this.registryUrl = val;
                    } else {
                        System.err.println("[OpsParam] 警告：registryUrl 参数为空，将使用默认注册中心地址");
                    }
                }
                if ("printLog".equals(key)) {
                    this.printLog = Boolean.parseBoolean(val);
                }
            } catch (Exception e) {
                System.err.println("[OpsParam] 警告：解析参数失败: " + param + " -> " + e.getMessage());
            }
        }
        System.err.println(this);
        return this;
    }

    public List<String> getClassNames() {
        return classNames;
    }

    public boolean isAll() {
        return isAll;
    }

    public boolean isAutoRegister() {
        return autoRegister;
    }

    public String getRegistryUrl() {
        return registryUrl;
    }

    public boolean isPrintLog() {
        return printLog;
    }


    @Override
    public String toString() {
        return "OpsParam{" +
                "classNames=" + classNames +
                ", isAll=" + isAll +
                ", autoRegister=" + autoRegister +
                ", registryUrl='" + registryUrl + '\'' +
                ", printLog=" + printLog +
                '}';
    }

}

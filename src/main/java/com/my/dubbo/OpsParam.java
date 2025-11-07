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
        String[] params = ops.split("&");
        for (String param : params) {
            String[] kv = param.split("=");
            String key = kv[0];
            String val = kv[1];
            if ("classNames".equals(key)) {
                this.classNames = Arrays.asList(val.split(","));
            }
            if ("isAll".equals(key)) {
                this.isAll = Boolean.parseBoolean(val);
            }
            if ("autoRegister".equals(key)) {
                this.autoRegister = Boolean.parseBoolean(val);
            }
            if ("registryUrl".equals(key)) {
                this.registryUrl = val;
            }
            if ("printLog".equals(key)) {
                this.printLog = Boolean.parseBoolean(val);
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

package com.my.dubbo;

import java.util.Arrays;
import java.util.List;

/**
 * @Author yangyu
 * @create 2020/4/24 下午1:45
 */
public class OpsParam {

    private List<String> classNames;

    private boolean isAll = true;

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

    @Override
    public String toString() {
        return "OpsParam{" +
                "classNames=" + classNames +
                '}';
    }

}

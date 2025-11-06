package com.my.dubbo;

import java.lang.instrument.Instrumentation;

/**
 * @Author yangyu
 * @create 2020/4/23 下午5:37
 */
public class Main {

    public static void premain(String agentOps, Instrumentation inst) {
        System.err.println("====Dubbo Agent Premain====");
        System.err.println("agentOps:" + agentOps);

        OpsParam opsParam = OpsParam.parse(agentOps);
        inst.addTransformer(new SeqTransformer(opsParam));

        // 如果启用了自动注册模式且配置了注册中心，初始化泛化调用
        if (opsParam.isAutoRegister() && opsParam.getRegistryUrl() != null) {
            GenericServiceInvoker.initialize(opsParam.getAppName(), opsParam.getRegistryUrl());
        }

    }

}

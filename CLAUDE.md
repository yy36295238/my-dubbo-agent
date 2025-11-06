# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概述

这是一个基于 Java Agent 的 Dubbo Mock 工具，用于在应用启动时通过字节码增强技术拦截 Dubbo 服务调用。项目提供两种工作模式：
1. **Mock 模式**（默认）：拦截 Dubbo 调用并抛出异常或返回模拟数据
2. **自动注册模式**：通过泛化调用自动注册并调用真实的 Dubbo 服务

## 核心架构

### 入口点和字节码增强
- **Main.java** (`com.my.dubbo.Main:11`): Java Agent 入口，通过 `premain` 方法注册字节码转换器
- **SeqTransformer.java**: 实现 `ClassFileTransformer` 接口，使用 Javassist 对 Dubbo 的 `ReferenceAnnotationBeanPostProcessor.doGetInjectedBean` 方法进行字节码增强
- 增强逻辑：在 Dubbo 注入 Bean 之前拦截，根据白名单策略决定是创建代理对象还是继续正常流程

### 参数配置系统
- **OpsParam.java**: 解析 Java Agent 启动参数，支持的参数格式为 `key1=value1&key2=value2`
  - `classNames`: 白名单类名列表（逗号分隔），例如 `UserService,OrderService`
  - `isAll`: 是否拦截所有 Dubbo 接口（默认 true）
  - `autoRegister`: 是否启用自动注册模式（默认 false）
  - `registryUrl`: 注册中心地址，例如 `zookeeper://127.0.0.1:2181`
  - `appName`: 应用名称，用于泛化调用

### 泛化调用机制
- **GenericServiceInvoker.java**: 封装了 Dubbo 泛化调用逻辑
  - 使用 `ReferenceConfigCache` 缓存泛化服务引用
  - 通过 Jackson 进行类型转换（Map → 目标对象类型）
  - 支持基本类型、复杂对象和集合类型的自动转换

### 工作流程
1. JVM 启动时调用 `Main.premain()`
2. 注册 `SeqTransformer` 字节码转换器
3. 当加载 `ReferenceAnnotationBeanPostProcessor` 类时，增强 `doGetInjectedBean` 方法
4. 运行时拦截 Dubbo 接口注入：
   - 如果匹配白名单规则，创建动态代理对象
   - 代理对象的方法调用：
     - 自动注册模式：尝试通过泛化调用真实服务
     - Mock 模式：抛出异常

## 构建和打包

### 构建项目
```bash
mvn clean package
```

### 打包说明
- 使用 `maven-assembly-plugin` 打包成 fat jar（包含所有依赖）
- MANIFEST.MF 中指定 `Premain-Class: com.my.dubbo.Main`
- 最终产物：`target/my-dubbo-agent.jar`

## 使用方式

### 基本用法（Mock 模式）
```bash
java -javaagent:my-dubbo-agent.jar="isAll=true" -jar your-application.jar
```

### 指定白名单类
```bash
java -javaagent:my-dubbo-agent.jar="isAll=false&classNames=UserService,OrderService" -jar your-application.jar
```

### 启用自动注册模式（泛化调用）
```bash
java -javaagent:my-dubbo-agent.jar="autoRegister=true&registryUrl=zookeeper://127.0.0.1:2181&appName=my-app" -jar your-application.jar
```

## 技术栈

- **Java 8**: 项目编译目标
- **Apache Dubbo 2.7.8**: 目标框架（provided scope）
- **Javassist**: 字节码操作库
- **Spring Framework 5.2.12**: 动态 Bean 注册（provided scope）
- **Hutool 5.8.16**: 工具库，主要用于获取 Spring 上下文
- **Jackson 2.12.3**: JSON 序列化，用于泛化调用的类型转换
- **Reflections 0.9.11**: 类扫描工具

## 关键代码位置

- 字节码增强逻辑：`SeqTransformer.java:34-79`
- 白名单匹配：`SeqTransformer.java:90-110`
- 动态代理创建：`SeqTransformer.java:113-135`
- 动态 Bean 注册：`SeqTransformer.java:140-171`
- 泛化调用入口：`GenericServiceInvoker.java:88-132`
- 类型转换处理：`GenericServiceInvoker.java:145-189`

## 依赖说明

大部分依赖使用 `provided` scope，因为：
- Spring、Dubbo、Hutool、Jackson 通常由宿主应用提供
- 只有 `reflections` 使用默认 scope，会被打包进 agent jar

## 限制和注意事项

- 仅支持基于注解的 Dubbo 服务注入（`@DubboReference` 或 `@Reference`）
- 字节码增强目标固定为 `org.apache.dubbo.config.spring.beans.factory.annotation.ReferenceAnnotationBeanPostProcessor`
- 泛化调用需要注册中心可访问，且目标服务已注册
- 类型转换依赖 Jackson，复杂对象需要有无参构造函数和标准 getter/setter
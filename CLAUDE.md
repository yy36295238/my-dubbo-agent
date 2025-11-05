# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概述

这是一个基于 Java Instrumentation API 的 Dubbo Agent 项目,用于在运行时动态修改 Dubbo 框架的类加载行为。主要功能是拦截 Dubbo 的 Reference 注解处理过程,为特定的 Dubbo 接口创建 Mock 代理对象。

## 核心架构

### 1. Agent 入口点
- **Main.java** (`src/main/java/com/my/dubbo/Main.java:11`): 实现 `premain` 方法,这是 Java Agent 的入口点
  - 解析 agent 启动参数
  - 注册 `SeqTransformer` 类转换器到 Instrumentation

### 2. 字节码转换器
- **SeqTransformer.java** (`src/main/java/com/my/dubbo/SeqTransformer.java:21`): 实现 `ClassFileTransformer` 接口
  - 目标类: `org.apache.dubbo.config.spring.beans.factory.annotation.ReferenceAnnotationBeanPostProcessor`
  - 目标方法: `doGetInjectedBean`
  - 使用 Javassist 在方法开头插入代码,拦截 Dubbo 接口注入逻辑
  - 为不匹配白名单的接口类创建 Mock 代理对象并注册到 Spring 容器

### 3. 参数配置
- **OpsParam.java** (`src/main/java/com/my/dubbo/OpsParam.java:10`): 解析 agent 启动参数
  - `classNames`: 白名单类名列表(逗号分隔)
  - `isAll`: 是否匹配所有接口(默认 true)
  - 参数格式: `key1=value1&key2=value2`

### 4. Mock 代理机制
- 当 Dubbo 接口不在白名单中时,创建动态代理对象
- 代理对象的所有方法调用都会抛出 `RuntimeException`,提示不支持的 Mock 方法
- 代理对象会被注册为 Spring 单例 Bean

## 常用命令

### 构建项目
```bash
mvn clean package
```
生成的 JAR 文件位于 `target/my-dubbo-agent.jar`,这是一个包含所有依赖的 fat jar。

### 编译
```bash
mvn compile
```

### 清理构建产物
```bash
mvn clean
```

### 使用 Agent
在 Java 应用启动时添加 JVM 参数:
```bash
java -javaagent:my-dubbo-agent.jar=classNames=ServiceA,ServiceB&isAll=false -jar your-app.jar
```

参数说明:
- `classNames`: 指定需要真实注入的 Dubbo 接口类名(简单类名)
- `isAll=false`: 只有白名单中的类才真实注入,其他类使用 Mock 代理

## 技术栈

- **Java 8**: 编译目标版本
- **Javassist**: 用于字节码操作和类转换
- **Java Instrumentation API**: 实现 Java Agent 功能
- **Spring Framework 5.2.12**: 动态 Bean 注册(provided scope)
- **Hutool 5.8.16**: Spring 工具类(provided scope)
- **Reflections 0.9.11**: 反射工具库

## 重要注意事项

1. **Provided Dependencies**: Spring 和 Hutool 依赖的 scope 是 `provided`,意味着这些依赖不会打包到最终的 JAR 中,运行时需要目标应用提供这些库

2. **目标环境要求**: 此 Agent 需要在使用 Dubbo 和 Spring 的应用中运行,且目标应用必须包含:
   - Apache Dubbo 框架
   - Spring Framework
   - Hutool 库

3. **字节码注入时机**: Agent 在类加载时进行字节码转换,因此必须在应用启动时通过 `-javaagent` 参数加载

4. **线程安全**: `SeqTransformer.opsParam` 是静态变量,在多线程环境下是安全的,因为它在 premain 阶段只初始化一次
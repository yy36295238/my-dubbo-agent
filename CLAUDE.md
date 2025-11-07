# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概述

这是一个 Dubbo Java Agent，用于在运行时对 Dubbo 消费端进行字节码增强。该 Agent 可以拦截 Dubbo 服务引用的创建过程，并根据配置进行模拟代理或通过泛化调用真实服务。

**核心功能：**
- 字节码增强：通过 Javassist 修改 Dubbo 的 `ReferenceAnnotationBeanPostProcessor` 类
- 动态代理：为未在白名单中的 Dubbo 接口创建代理对象
- 泛化调用：支持通过 Dubbo 泛化调用获取真实的服务结果
- 自动注册：第一次调用时自动注册真实的 Dubbo 消费者

## 项目结构

```
src/main/java/com/my/dubbo/
├── Main.java                      # Agent 入口点，实现 premain 方法
├── SeqTransformer.java            # 字节码转换器，使用 Javassist 增强字节码
├── GenericServiceInvoker.java     # 泛化调用工具，通过 Dubbo 泛化接口调用真实服务
├── OpsParam.java                  # Agent 启动参数解析
└── utils/
    ├── JsonUtils.java             # JSON 序列化/反序列化工具
    ├── PrintUtils.java            # 日志打印工具
    └── StringUtils.java           # 字符串工具类
```

## 核心架构说明

### 1. Agent 启动流程 (Main.java:11)
- JVM 在启动时调用 `premain()` 方法
- 解析 Agent 启动参数到 `OpsParam` 对象
- 向 Instrumentation 注册 `SeqTransformer`
- 如果启用自动注册模式，初始化泛化调用工具

### 2. 字节码增强流程 (SeqTransformer.java:32)
- `transform()` 方法在类加载时被调用
- 只对 `org.apache.dubbo.config.spring.beans.factory.annotation.ReferenceAnnotationBeanPostProcessor` 进行增强
- 使用 Javassist 在 `doGetInjectedBean()` 方法前插入代理创建逻辑
- 检查是否在白名单中，若不在则创建 Spring Bean 并返回代理对象

### 3. 泛化调用流程 (GenericServiceInvoker.java:50)
- 通过 Dubbo 注册中心地址创建 Dubbo 消费端配置
- 为每个 Dubbo 接口创建泛化服务引用（缓存机制）
- 调用时将返回结果通过 JSON 序列化/反序列化转换为目标类型
- 支持基本类型、复杂对象、集合等类型的自动转换

## Agent 参数配置

通过 `-javaagent` 启动参数传入，格式为 `key1=val1&key2=val2`

**支持参数：**
- `classNames`: 白名单类名，逗号分隔（如：`MyService,YourService`）
- `isAll`: 是否对所有接口创建代理（默认 false）
- `autoRegister`: 是否启用自动注册模式（默认 true）
- `registryUrl`: Dubbo 注册中心地址（默认：`zookeeper://10.200.15.8:2181`）
- `printLog`: 是否打印详细日志（默认 false）

**启动示例：**
```bash
java -javaagent:/path/to/my-dubbo-agent.jar=isAll=true&autoRegister=true&registryUrl=zookeeper://127.0.0.1:2181 \
  -cp /path/to/app.jar \
  com.example.Application
```

## 常用开发命令

### 构建项目
```bash
# 清理并编译
mvn clean compile

# 打包为 Agent JAR（包含所有依赖）
mvn clean package

# 快速打包
mvn package
```

### 查看打包结果
```bash
# 查看 JAR 内容
jar tf target/my-dubbo-agent.jar

# 验证 Manifest 中的 Premain-Class
unzip -p target/my-dubbo-agent.jar META-INF/MANIFEST.MF
```

### 运行和测试
```bash
# 使用 Agent 启动应用
java -javaagent:target/my-dubbo-agent.jar=classNames=MyService \
  -cp target/classes:$CLASSPATH \
  com.example.MainClass
```

## 关键依赖说明

- **Javassist**: 字节码生成和修改框架，用于运行时修改类
- **Dubbo**: 提供泛化调用接口和 RPC 框架
- **Spring Framework**: 用于 Bean 注册和应用上下文管理
- **Jackson**: JSON 序列化/反序列化
- **Hutool**: 工具库，主要使用 `SpringUtil` 获取应用上下文

## 常见问题处理

1. **泛化调用失败**: 检查 `registryUrl` 是否正确指向 Dubbo 注册中心
2. **Bean 注册冲突**: 如果 Spring 容器中已存在同名 Bean，Agent 会跳过注册
3. **类型转换异常**: 复杂对象的类型转换依赖 JSON 序列化，确保对象能正确序列化
4. **性能问题**: 在 `GenericServiceInvoker.java` 中已实现缓存机制，避免重复创建泛化服务引用

## 开发注意事项

- Agent 的字节码增强是全局的，影响整个 JVM，需谨慎处理
- 泛化调用的结果类型转换通过 JSON 完成，复杂嵌套对象可能丢失泛型信息
- `OpsParam.registryUrl` 的默认值需根据实际环境调整
- 在修改 `SeqTransformer.containsClass()` 方法时，确保只增强必要的类以避免性能影响

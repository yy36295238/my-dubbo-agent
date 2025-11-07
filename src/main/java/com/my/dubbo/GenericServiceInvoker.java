package com.my.dubbo;

import com.my.dubbo.utils.JsonUtils;
import org.apache.dubbo.config.ApplicationConfig;
import org.apache.dubbo.config.ReferenceConfig;
import org.apache.dubbo.config.RegistryConfig;
import org.apache.dubbo.config.utils.ReferenceConfigCache;
import org.apache.dubbo.rpc.service.GenericService;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dubbo 泛化调用工具
 * 用于在运行时通过泛化调用真实的 Dubbo 服务
 *
 * @Author yangyu
 */
public class GenericServiceInvoker {

    /**
     * 缓存已创建的泛化服务引用
     */
    private static final Map<String, GenericService> genericServiceCache = new ConcurrentHashMap<>();

    /**
     * 应用配置
     */
    private static volatile ApplicationConfig applicationConfig;

    /**
     * 注册中心配置
     */
    private static volatile RegistryConfig registryConfig;

    /**
     * 是否启用泛化调用
     */
    private static volatile boolean enabled = false;

    /**
     * 初始化泛化调用配置
     *
     * @param registryUrl 注册中心地址
     */
    public static void initialize(String registryUrl) {
        if (applicationConfig == null) {
            synchronized (GenericServiceInvoker.class) {
                if (applicationConfig == null) {
                    applicationConfig = new ApplicationConfig();
                    applicationConfig.setName("dubbo-agent-generic");

                    if (registryUrl != null && !registryUrl.trim().isEmpty()) {
                        registryConfig = new RegistryConfig();
                        registryConfig.setAddress(registryUrl);
                        enabled = true;
                        System.err.println("[Generic Invoker] 泛化调用已初始化: registry=" + registryUrl);
                    } else {
                        System.err.println("[Generic Invoker] 警告：未配置注册中心地址，泛化调用将不可用");
                    }
                }
            }
        }
    }

    /**
     * 检查是否已启用泛化调用
     */
    public static boolean isEnabled() {
        return enabled;
    }

    /**
     * 通过泛化调用执行方法
     *
     * @param interfaceClass 接口类
     * @param method         方法对象
     * @param args           方法参数
     * @return 调用结果
     */
    public static Object invoke(Class<?> interfaceClass, Method method, Object[] args) {
        if (!enabled) {
            System.err.println("[Generic Invoker] 泛化调用未启用，无法调用: " + interfaceClass.getName());
            return null;
        }

        if (method.getName().equals("toString")) {
            return null;
        }

        long start = System.currentTimeMillis();

        try {
            String interfaceName = interfaceClass.getName();
            GenericService genericService = getOrCreateGenericService(interfaceName);

            if (genericService == null) {
                System.err.println("[Generic Invoker] 获取泛化服务失败: " + interfaceName);
                return null;
            }

            // 准备方法参数类型
            String[] parameterTypes = new String[method.getParameterCount()];
            Class<?>[] paramTypes = method.getParameterTypes();
            for (int i = 0; i < paramTypes.length; i++) {
                parameterTypes[i] = paramTypes[i].getName();
            }


            // 执行泛化调用
            String methodName = method.getName();

            String fullName = interfaceName + "." + methodName;

            System.err.println("[Generic Invoker] 调用泛化服务: " + fullName + "()");

            Object result = genericService.$invoke(methodName, parameterTypes, args);

            System.err.println(String.format("[Generic Invoker] 泛化调用成功: %s() ,cost: %d (ms) -> %s, ", fullName, System.currentTimeMillis() - start, JsonUtils.toJson(result)));

            // 类型转换：将泛化调用返回的 Map 转换为实际类型
            Class<?> returnType = method.getReturnType();
            if (result != null && !returnType.equals(Void.TYPE)) {
                result = convertResult(result, returnType, method, fullName);
            }

            return result;

        } catch (Exception e) {
            System.err.println("[Generic Invoker] 泛化调用失败: " + interfaceClass.getName() + "." + method.getName());
            System.err.println("[Generic Invoker] 错误信息: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException(e.getMessage());
        }
    }

    public static Class<?> getListGenericType(Method method) {
        // 获取泛型返回类型
        Type returnType = method.getGenericReturnType();

        if (returnType instanceof ParameterizedType) {
            ParameterizedType paramType = (ParameterizedType) returnType;

            // 获取实际的类型参数
            Type[] actualTypeArguments = paramType.getActualTypeArguments();

            if (actualTypeArguments.length > 0) {
                Type firstType = actualTypeArguments[0];

                if (firstType instanceof Class) {
                    return (Class<?>) firstType;
                }
            }
        }

        return Object.class; // 没有泛型信息或不是 ParameterizedType
    }

    /**
     * 转换泛化调用返回的结果到目标类型
     * Dubbo 泛化调用返回规则：
     * - 基本类型：直接返回
     * - 复杂对象：返回 Map<String, Object>
     * - 集合：返回 List<Object>
     *
     * @param result     泛化调用返回的结果
     * @param returnType 目标返回类型
     * @param method
     * @param fullName
     * @return 转换后的结果
     */
    private static <T> T convertResult(Object result, Class<T> returnType, Method method, String fullName) {
        try {
            // 如果返回类型是基本类型或其包装类，或者类型已经匹配，直接返回
            if (returnType.isPrimitive() ||
                    returnType.equals(String.class) ||
                    returnType.equals(Integer.class) ||
                    returnType.equals(Long.class) ||
                    returnType.equals(Double.class) ||
                    returnType.equals(Float.class) ||
                    returnType.equals(Boolean.class) ||
                    returnType.equals(Byte.class) ||
                    returnType.equals(Short.class) ||
                    returnType.equals(Character.class)) {
                return (T) result;
            }

            String jsonData = JsonUtils.toJson(result);


            // 如果是集合类型
            if (result instanceof java.util.List) {
                Class<?> genericType = getListGenericType(method);
                System.err.println("[Generic Invoker] 转换 List 类型结果到 " + returnType.getName() + "，泛型类型: " + genericType.getName());
                // 通过 JSON 序列化和反序列化进行类型转换
                List<?> list = JsonUtils.toObj(jsonData, List.class, genericType);
                if (list == null) {
                    System.err.println("[Generic Invoker] 类型转换失败,fullName:" + fullName);
                    return null;
                } else {
                    System.err.println("[Generic Invoker] 类型转换成功,fullName:" + fullName);
                }
                return (T) list;
            }

            // 如果是 Map 或复杂对象，使用 JSON 进行转换
            System.err.println("[Generic Invoker] 转换 对象 类型结果到 " + returnType.getName());
            // 通过 JSON 序列化和反序列化进行类型转换
            Object converted = JsonUtils.toObj(jsonData, returnType);
            if (converted == null) {
                System.err.println("[Generic Invoker] 类型转换失败,fullName:" + fullName);
                return null;
            } else {
                System.err.println("[Generic Invoker] 类型转换成功,fullName:" + fullName);
            }
            return (T) converted;

        } catch (Exception e) {
            System.err.println("[Generic Invoker] 类型转换失败: " + fullName + "()" + " -> " + e.getMessage());
            System.err.println("[Generic Invoker] 返回原始结果，可能导致类型转换异常：" + fullName + "()");
            return (T) result;
        }
    }

    /**
     * 获取或创建泛化服务引用
     *
     * @param interfaceName 接口全限定名
     * @return 泛化服务实例
     */
    private static GenericService getOrCreateGenericService(String interfaceName) {
        return genericServiceCache.computeIfAbsent(interfaceName, key -> {
            try {
                System.err.println("[Generic Invoker] 创建泛化服务引用: " + interfaceName);

                ReferenceConfig<GenericService> reference = new ReferenceConfig<>();
                reference.setApplication(applicationConfig);
                if (registryConfig != null) {
                    reference.setRegistry(registryConfig);
                }
                reference.setInterface(interfaceName);
                reference.setGeneric("true");
                reference.setTimeout(10000); // 默认超时 10 秒
                reference.setRetries(0); // 不重试

                // 使用缓存管理
                ReferenceConfigCache cache = ReferenceConfigCache.getCache();
                GenericService genericService = cache.get(reference);

                System.err.println("[Generic Invoker] 泛化服务引用创建成功: " + interfaceName);
                return genericService;

            } catch (Exception e) {
                System.err.println("[Generic Invoker] 创建泛化服务引用失败: " + interfaceName);
                System.err.println("[Generic Invoker] 错误信息: " + e.getMessage());
                e.printStackTrace();
                return null;
            }
        });
    }
}

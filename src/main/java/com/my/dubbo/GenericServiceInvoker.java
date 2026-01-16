package com.my.dubbo;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.my.dubbo.utils.JsonUtils;
import org.apache.dubbo.config.ApplicationConfig;
import org.apache.dubbo.config.ReferenceConfig;
import org.apache.dubbo.config.RegistryConfig;
import org.apache.dubbo.config.utils.ReferenceConfigCache;
import org.apache.dubbo.rpc.service.GenericService;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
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
            // 使用 getGenericReturnType() 获取完整的泛型信息
            Type genericReturnType = method.getGenericReturnType();
            Class<?> returnType = method.getReturnType();

            if (result != null && !returnType.equals(Void.TYPE)) {
                result = convertResult(result, genericReturnType, returnType, fullName);
            }

            return result;

        } catch (Exception e) {
            System.err.println("[Generic Invoker] 泛化调用失败: " + interfaceClass.getName() + "." + method.getName());
            System.err.println("[Generic Invoker] 错误信息: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException(e.getMessage());
        }
    }

    /**
     * 转换泛化调用返回的结果到目标类型
     * Dubbo 泛化调用返回规则：
     * - 基本类型：直接返回
     * - 复杂对象：返回 Map<String, Object> (通常是 LinkedHashMap)
     * - 集合：返回 List<Object>
     * <p>
     * 本方法通过 Jackson 的 JavaType 系统保留完整的泛型信息，支持：
     * - List<T>
     * - Map<K, V>
     * - List<Map<String, Object>>
     * - 嵌套泛型对象
     *
     * @param result            泛化调用返回的结果
     * @param genericReturnType 完整的泛型返回类型（从 Method.getGenericReturnType() 获取）
     * @param returnType        原始返回类型 Class
     * @param fullName          方法全名（用于日志）
     * @return 转换后的结果
     */
    private static <T> T convertResult(Object result, Type genericReturnType, Class<?> returnType, String fullName) {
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

            // 序列化为 JSON
            String jsonData = JsonUtils.toJson(result);

            // 构造 Jackson JavaType，保留完整的泛型信息
            TypeFactory typeFactory = JsonUtils.getTypeFactory();
            JavaType javaType = buildJavaType(typeFactory, genericReturnType);

            System.err.println("[Generic Invoker] 转换类型: " + javaType.toString() + " <- " + result.getClass().getSimpleName());

            // 使用 JavaType 进行反序列化，保留泛型信息
            Object converted = JsonUtils.toObj(jsonData, javaType);

            if (converted == null) {
                System.err.println("[Generic Invoker] 类型转换失败: " + fullName);
                return null;
            } else {
                System.err.println("[Generic Invoker] 类型转换成功: " + fullName);
            }

            return (T) converted;

        } catch (Exception e) {
            System.err.println("[Generic Invoker] 类型转换异常: " + fullName + " -> " + e.getMessage());
            e.printStackTrace();
            System.err.println("[Generic Invoker] 返回原始结果，可能导致类型转换异常：" + fullName);
            return (T) result;
        }
    }

    /**
     * 递归构造 Jackson JavaType，支持复杂的嵌套泛型类型
     * <p>
     * 支持的类型：
     * - 原始类型和普通 Class
     * - ParameterizedType（如 List<String>, Map<String, User>）
     * - TypeVariable（泛型变量，退化为 Object.class）
     * - WildcardType（通配符类型，如 ? extends Number）
     * - 数组类型
     *
     * @param typeFactory Jackson TypeFactory
     * @param type        Java Type（可能是 ParameterizedType、Class、TypeVariable 等）
     * @return 对应的 Jackson JavaType
     */
    private static JavaType buildJavaType(TypeFactory typeFactory, Type type) {
        // 1. 普通 Class 类型
        if (type instanceof Class) {
            return typeFactory.constructType((Class<?>) type);
        }

        // 2. 参数化类型（如 List<T>、Map<K, V>）
        if (type instanceof ParameterizedType) {
            ParameterizedType paramType = (ParameterizedType) type;
            Type rawType = paramType.getRawType();
            Type[] typeArgs = paramType.getActualTypeArguments();

            // 递归构造泛型参数的 JavaType
            JavaType[] javaTypeArgs = new JavaType[typeArgs.length];
            for (int i = 0; i < typeArgs.length; i++) {
                javaTypeArgs[i] = buildJavaType(typeFactory, typeArgs[i]);
            }

            // 处理常见的集合类型
            if (rawType instanceof Class) {
                Class<?> rawClass = (Class<?>) rawType;

                // List<T>、Set<T> 等集合类型
                if (List.class.isAssignableFrom(rawClass) || java.util.Set.class.isAssignableFrom(rawClass)) {
                    return typeFactory.constructCollectionType((Class<? extends java.util.Collection>) rawClass, javaTypeArgs[0]);
                }

                // Map<K, V> 类型
                if (Map.class.isAssignableFrom(rawClass)) {
                    return typeFactory.constructMapType((Class<? extends Map>) rawClass, javaTypeArgs[0], javaTypeArgs[1]);
                }

                // 其他泛型类型（如自定义泛型类）
                return typeFactory.constructParametricType(rawClass, javaTypeArgs);
            }
        }

        // 3. 泛型变量（如 T、E、K、V），无法在运行时获取具体类型，退化为 Object
        if (type instanceof TypeVariable) {
            System.err.println("[Generic Invoker] 警告：遇到泛型变量 " + type + "，退化为 Object.class");
            return typeFactory.constructType(Object.class);
        }

        // 4. 通配符类型（如 ? extends Number、? super Integer）
        if (type instanceof WildcardType) {
            WildcardType wildcardType = (WildcardType) type;
            Type[] upperBounds = wildcardType.getUpperBounds();

            // 使用上界（extends）作为实际类型
            if (upperBounds.length > 0) {
                return buildJavaType(typeFactory, upperBounds[0]);
            }

            // 如果没有上界，退化为 Object
            System.err.println("[Generic Invoker] 警告：通配符类型 " + type + " 无上界，退化为 Object.class");
            return typeFactory.constructType(Object.class);
        }

        // 5. 数组类型
        if (type instanceof java.lang.reflect.GenericArrayType) {
            java.lang.reflect.GenericArrayType arrayType = (java.lang.reflect.GenericArrayType) type;
            JavaType componentType = buildJavaType(typeFactory, arrayType.getGenericComponentType());
            return typeFactory.constructArrayType(componentType);
        }

        // 默认情况：尝试直接构造类型
        System.err.println("[Generic Invoker] 警告：未知类型 " + type + "，尝试直接构造");
        return typeFactory.constructType(type);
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

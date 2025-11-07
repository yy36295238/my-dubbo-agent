package com.my.dubbo;

import cn.hutool.extra.spring.SpringUtil;
import javassist.ClassPool;
import javassist.CtClass;
import javassist.CtMethod;
import javassist.LoaderClassPath;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.support.GenericApplicationContext;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.lang.reflect.Proxy;
import java.security.ProtectionDomain;

import static com.my.dubbo.utils.PrintUtils.printLog;

/**
 * @Author yangyu
 * @create 2020/4/23 下午6:29
 */
public class SeqTransformer implements ClassFileTransformer {

    private static OpsParam opsParam;

    public SeqTransformer(OpsParam opsParam) {
        this.opsParam = opsParam;
    }

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined, ProtectionDomain protectionDomain, byte[] classfileBuffer) throws IllegalClassFormatException {
        return enhance(className, classfileBuffer);
    }

    private byte[] enhance(String className, byte[] classfileBuffer) {
        className = className.replaceAll("/", ".");
        if (!containsClass(className)) {
            return classfileBuffer;
        }
        ClassPool pool = ClassPool.getDefault();
        try {
            pool.appendClassPath(new LoaderClassPath(Thread.currentThread().getContextClassLoader()));
            CtClass ctClass = pool.get(className);
            if (ctClass.isInterface() || ctClass.isAnnotation()) {
                return classfileBuffer;
            }

            CtMethod[] declaredMethods = ctClass.getDeclaredMethods();
            for (CtMethod ctMethod : declaredMethods) {
                if (!ctMethod.isEmpty()) {
                    if (!ctMethod.getName().equals("doGetInjectedBean")) {
                        continue;
                    }
                    System.err.println("my methodName:" + ctMethod.getName());


                    String str = "if (!com.my.dubbo.SeqTransformer.isMatch($4)) {" +
                            "  com.my.dubbo.SeqTransformer.createBean($4);" +
                            "return com.my.dubbo.SeqTransformer.newProxyInstance($4);" +
                            "}";
                    ctMethod.insertBefore(str);
                }
            }
            return ctClass.toBytecode();
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    public boolean containsClass(String className) {
//        System.err.println("my className:" + className);
        if (!"org.apache.dubbo.config.spring.beans.factory.annotation.ReferenceAnnotationBeanPostProcessor".equals(className)) {
            return false;
        }

        return true;
    }

    public static boolean isMatch(Class<?> clazz) {
        boolean matched;

        if (opsParam.isAll()) {
            matched = true;
        } else {
            matched = false;

            // 检查静态白名单
            if (opsParam.getClassNames() != null) {
                for (String whiteClassName : opsParam.getClassNames()) {
                    printLog(opsParam, "isMatch clazzName:" + clazz.getSimpleName());
                    if (clazz.getSimpleName().equals(whiteClassName)) {
                        matched = true;
                        break;
                    }
                }
            }
        }
        return matched;
    }


    public static <T> T newProxyInstance(Class<T> clazz) {
        printLog(opsParam, "newProxyInstance clazz:" + clazz);
        return (T) Proxy.newProxyInstance(clazz.getClassLoader(), new Class[]{clazz}, (proxy, method, args1) -> {
            // 自动注册模式：第一次调用时添加到动态白名单
            if (opsParam.isAutoRegister()) {
                // 如果启用了泛化调用，尝试通过泛化调用获取真实结果
                if (GenericServiceInvoker.isEnabled()) {
                    try {
                        Object result = GenericServiceInvoker.invoke(clazz, method, args1);
                        // 如果泛化调用成功，返回结果
                        if (result != null || !method.getReturnType().isPrimitive()) {
                            return result;
                        }
                    } catch (Exception e) {
                        System.err.println("[Auto Register] 泛化调用失败，返回默认值: " + e.getMessage());
                    }
                }
            }

            // 非发现模式且非自动注册模式：抛出异常
            throw new RuntimeException("dubbo agent mock not support method:" + clazz.getSimpleName() + "." + method.getName());
        });
    }

    /**
     * 动态创建Bean
     */
    public static <T> void createBean(Class<T> clazz) {

        T newProxyInstance = newProxyInstance(clazz);


        String beanName = clazz.getSimpleName();
        printLog(opsParam, "create spring bean name: " + beanName);
        ApplicationContext applicationContext = SpringUtil.getApplicationContext();
        try {
            // 获取BeanDefinitionRegistry
            DefaultListableBeanFactory beanFactory = (DefaultListableBeanFactory)
                    ((GenericApplicationContext) applicationContext).getBeanFactory();

            // 检查是否已存在该Bean
            if (beanFactory.containsBeanDefinition(beanName)) {
                System.err.println("Bean '" + beanName + "' already exists");
                return;
            }

            beanFactory.registerSingleton(beanName, newProxyInstance);


            // 立即初始化Bean
            applicationContext.getBean(beanName);

            printLog(opsParam, "Successfully created bean: " + beanName);

        } catch (Exception e) {
            System.err.println("Failed to create bean: " + e.getMessage());
        }
    }
}

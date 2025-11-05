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

//                    // 在方法开始处添加局部变量声明
//                    ctMethod.addLocalVariable("_startTime_", CtClass.longType);
//
//
//                    // 在方法开始处记录开始时间
//                    ctMethod.insertBefore("_startTime_ = System.currentTimeMillis();");
//
//                    // 在方法结束处输出耗时
//                    ctMethod.insertAfter("System.err.println(\"Dubbo Consume Method " + ctMethod.getName() + " cost: \" + (System.currentTimeMillis() - _startTime_) + \"ms\");");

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
        if (opsParam.isAll()) {
            return true;
        }
        for (String whiteClassName : opsParam.getClassNames()) {
            System.err.println("isMatch clazzName:" + clazz.getSimpleName());
            if (clazz.getSimpleName().equals(whiteClassName)) {
                return true;
            }
        }
        return false;
    }


    public static <T> T newProxyInstance(Class<T> clazz) {
        System.err.println("newProxyInstance clazz:" + clazz);
        return (T) Proxy.newProxyInstance(clazz.getClassLoader(), new Class[]{clazz}, (proxy, method, args1) -> {
            throw new RuntimeException("dubbo mock not support method:" + clazz.getSimpleName());
        });
    }

    /**
     * 动态创建Bean
     */
    public static <T> void createBean(Class<T> clazz) {

        T newProxyInstance = newProxyInstance(clazz);


        String beanName = clazz.getSimpleName();
        System.err.println("create bean name: " + beanName);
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

            System.out.println("Successfully created bean: " + beanName);

        } catch (Exception e) {
            System.err.println("Failed to create bean: " + e.getMessage());
        }
    }
}

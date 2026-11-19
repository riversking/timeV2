package com.rivers.mybatisui;

import com.github.davidfantasy.mybatisplus.generatorui.GeneratorConfig;
import com.github.davidfantasy.mybatisplus.generatorui.MybatisPlusToolsApplication;
import com.github.davidfantasy.mybatisplus.generatorui.mbp.NameConverter;

public class MybatisUiApplication {

    public static void main(String[] args) {
        String password = System.getProperty("mybatis.ui.db.password",
                System.getenv("MYBATIS_UI_DB_PASSWORD"));
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "缺少数据库口令：请设置环境变量 MYBATIS_UI_DB_PASSWORD");
        }
        GeneratorConfig config = GeneratorConfig.builder()
                .jdbcUrl(System.getProperty("mybatis.ui.jdbc.url",
                        System.getenv().getOrDefault("MYBATIS_UI_JDBC_URL",
                                "jdbc:mysql://127.0.0.1:3306/timer_admin")))
                .userName(System.getProperty("mybatis.ui.db.user",
                        System.getenv().getOrDefault("MYBATIS_UI_DB_USER", "root")))
                .password(password)
                .driverClassName("com.mysql.cj.jdbc.Driver")
                //数据库schema，MSSQL,PGSQL,ORACLE,DB2类型的数据库需要指定
//                .schemaName("myBusiness")
                //数据库表前缀，生成entity名称时会去掉(v2.0.3新增)
                //如果需要修改entity及其属性的命名规则，以及自定义各类生成文件的命名规则，可自定义一个NameConverter实例，覆盖相应的名称转换方法，详细可查看该接口的说明：
                .nameConverter(new NameConverter() {
                    /**
                     * 自定义Service类文件的名称规则，entityName是NameConverter.entityNameConvert处理表名后的返回结果，如有特别的需求可以自定义实现
                     */
                    @Override
                    public String serviceNameConvert(String entityName) {
                        return entityName + "Service";
                    }

                    /**
                     * 自定义Controller类文件的名称规则
                     */
                    @Override
                    public String controllerNameConvert(String entityName) {
                        return entityName + "Controller";
                    }
                })
                //所有生成的java文件的父包名，后续也可单独在界面上设置
                .basePackage("com.rivers.user")
                .port(8068)
                .build();
        MybatisPlusToolsApplication.run(config);
    }

}

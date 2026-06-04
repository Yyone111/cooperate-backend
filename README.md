# Cooperate 伙伴匹配 — 后端

基于 Spring Boot + MyBatis-Plus + Redis 构建的伙伴匹配系统后端服务。

## 技术栈

- **框架**：Spring Boot 2.6.4
- **语言**：Java 8
- **ORM**：MyBatis-Plus 3.5.1
- **数据库**：MySQL
- **缓存 / 分布式锁**：Redis（Spring Data Redis + Redisson）
- **Session**：Spring Session（Redis）
- **API 文档**：Knife4j
- **工具库**：Apache Commons Lang3 / Collections4、Gson、EasyExcel、Lombok

## 项目结构

```
src/main/java/com/ityy/cooperate/
├── common/            # 公共类（响应体、错误码、分页请求、工具类）
├── config/            # 配置类（MyBatis-Plus、Redis、Redisson、Swagger、WebMVC）
├── constant/          # 常量
├── controller/        # 接口层
│   ├── UserController.java
│   └── TeamController.java
├── exception/         # 自定义异常 + 全局异常处理
├── job/               # 定时任务
├── mapper/            # MyBatis Mapper
├── model/
│   ├── domain/        # 实体类（User、Team）
│   └── request/       # 请求体
├── service/           # 业务逻辑层
└── utils/             # 工具类
```

## 环境要求

- JDK 8+
- MySQL 5.7+
- Redis 5+
- Maven 3.5+

## 本地开发

```bash
# 1. 创建数据库并导入表结构
# 执行 sql 目录下的建表语句

# 2. 修改数据库和 Redis 配置
# 编辑 src/main/resources/application.yml

# 3. 启动服务
mvn spring-boot:run

# 4. 打包
mvn package -DskipTests
```

## 环境配置

| 配置文件 | 用途 |
|------|------|
| `application.yml` | 公共配置 |
| `application-test.yml` | 测试环境 |
| `application-prod.yml` | 生产环境 |

指定环境启动：
```bash
java -jar cooperate-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

## API 文档

启动后访问：`http://localhost:8080/api/doc.html`

## 核心功能

- 用户注册 / 登录（Session 管理）
- 队伍创建、加入、退出、解散
- 用户标签匹配搜索
- 分页查询 + 条件筛选
- 全局异常处理 + 统一响应体
- Redis 分布式锁（Redisson）

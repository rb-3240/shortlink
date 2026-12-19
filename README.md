# shortlink

短链接服务：把长网址变成短码，访问短码自动跳转回原网址，并记录访问次数。

## 技术栈

- Java 25 / Spring Boot 4.1.4
- MyBatis + MySQL 8
- Maven

## 运行

1. 准备一个 MySQL 数据库（默认库名 `shortlink`）：

```sql
CREATE DATABASE shortlink DEFAULT CHARACTER SET utf8mb4;
```

2. 设置数据库密码环境变量（不要写进代码）：

```bash
export DB_PASSWORD=你的密码
```

3. 启动：

```bash
mvn spring-boot:run
```

4. 测试：

```bash
curl http://127.0.0.1:8080/api/ping
# {"status":"ok","service":"shortlink"}
```

## 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/ping` | 连通性测试 |

## 进度

- [x] 项目骨架
- [ ] 创建短链 `POST /api/links`
- [ ] 短码跳转 `GET /{code}`
- [ ] 访问统计
- [ ] 简单页面

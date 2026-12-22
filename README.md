# shortlink

短链接服务：把长网址变成短码，访问短码自动跳转回原网址，并记录访问次数。

## 技术栈

- Java 25 / Spring Boot 4.1.4
- MyBatis + MySQL 8
- Redis 7（跳转结果缓存）
- Maven
- Docker Compose（一键启动应用 + 数据库 + 缓存）

## Docker Compose 一键启动（推荐）

不用在本机装 MySQL，也不用装 JDK，只要有 Docker 就能跑。

1. 复制环境变量模板，填上你想给数据库 root 设置的密码（`.env` 已被 `.gitignore` 忽略，不会提交）：

```bash
cp .env.example .env
# 编辑 .env：DB_PASSWORD=你的密码
```

2. 构建并启动：

```bash
docker compose up -d --build
```

3. 等三个容器都变为 healthy / running 后访问：

- 页面：<http://127.0.0.1:8080/>
- 数据库：`127.0.0.1:3307`（容器内是 3306，宿主机映射到 3307，避免和本机已有 MySQL 冲突）
- 缓存：`127.0.0.1:6380`（容器内是 6379，宿主机映射到 6380，避开本机已有 Redis）

4. 常用命令：

```bash
docker compose ps          # 查看容器状态
docker compose logs -f app # 查看应用日志
docker compose down        # 停止并删除容器（数据卷保留，数据不丢）
docker compose down -v     # 连同数据卷一起删（数据清空，慎用）
```

说明：

- 应用镜像用**多阶段构建**：第一阶段用 `maven` 镜像编译打包，第二阶段只把生成的 jar 拷进 `eclipse-temurin:25-jre` 镜像，最终镜像不含 Maven 和源码包。
- 数据库用 `mysqladmin ping` 做健康检查，应用配置了 `depends_on: condition: service_healthy`，数据库真正可用后应用才启动。
- 数据存在命名卷 `mysql-data` 中，重启、重建容器数据都在。

## 运行（本机直接跑）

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
| POST | `/api/links` | 创建短链 |
| GET | `/{code}` | 短码跳转（302） |

### 创建短链 `POST /api/links`

请求体（`url` 必填，`expiresAt` 可选，不传表示永不过期）：

```json
{
  "url": "https://github.com/rb-3240/shortlink",
  "expiresAt": "2027-01-01T00:00:00"
}
```

成功返回 `201`：

```json
{
  "shortCode": "j6Iyy5",
  "shortUrl": "http://127.0.0.1:8080/j6Iyy5",
  "originalUrl": "https://github.com/rb-3240/shortlink",
  "createdAt": "2026-12-20T19:34:31",
  "expiresAt": null
}
```

出错返回 `400`，格式为 `{"error": "提示信息"}`，例如 url 为空、不是 `http://` 或 `https://` 开头、过期时间早于当前时间。

### 短码跳转 `GET /{code}`

`{code}` 为 6 位字母或数字，例如 `GET /ch6ugJ`。

| 情况 | 状态码 | 响应 |
| --- | --- | --- |
| 短码存在且未过期 | `302 Found` | 响应头 `Location` 指向原始网址，浏览器自动跳转 |
| 短码不存在 | `404 Not Found` | `{"error": "短码不存在：xxxxxx"}` |
| 短链已过期 | `410 Gone` | `{"error": "短链已过期：xxxxxx"}` |

每次成功跳转会记录一次访问：`link.click_count` 加 1，同时向 `link_click` 表插入一条访问明细。两件事在同一个事务里完成（`@Transactional`），要么都成功，要么都回滚。

## 数据表

| 表 | 说明 |
| --- | --- |
| `link` | 短链主表：短码、原始网址、点击次数、创建时间、过期时间 |
| `link_click` | 访问明细表：哪条短链、什么时候被访问 |

## 设计说明

**短码如何生成**：用 `SecureRandom` 随机生成 6 位 `[a-zA-Z0-9]` 短码（62^6 ≈ 568 亿种组合）。插入时依赖数据库 `short_code` 唯一索引兜底：撞码时 MySQL 抛出唯一键冲突，代码捕获后重新生成，最多重试 5 次。没有采用「先查再插」的写法，是因为并发下「查」和「插」之间有窗口，两个请求可能同时查到「不存在」然后都插入；把判重交给唯一索引是原子的，没有竞态。

**为什么用 302 而不是 301**：301 是永久重定向，浏览器会缓存，短码指向一变老访客还会被送去旧地址；302 每次都会重新请求服务端，改指向和统计访问都不受影响。

**访问统计的一致性**：跳转时「`click_count + 1`」和「向 `link_click` 插一条明细」放在同一个事务里（`@Transactional` 加在 Service 入口方法），任何一步失败整体回滚，不会出现「加了计数没明细」。计数写成 SQL 里的 `click_count = click_count + 1` 让数据库自己加，而不是先查出来再写回，避免并发时丢更新。

**Redis 缓存跳转**：跳转时先查 Redis（key 为 `short:code:{短码}`，value 为 `id|原始网址`），命中就直接返回原网址，省掉一次数据库查询；未命中再查 MySQL 并把结果写回 Redis。要点：

- **TTL 取「1 小时」与「链接剩余有效期」中的较小值**，保证缓存不会比链接活得久，否则链接过期后仍会被缓存放行。
- **缓存只承担「读」，不承担「计数」**：命中缓存后仍执行 `click_count + 1` 和明细插入，访问统计始终准确落库。
- **缓存故障不影响跳转**：Redis 读写异常被捕获后直接退回查数据库；同时把连接/命令超时调到 500ms，避免 Redis 挂掉时请求卡住。实测停掉 Redis 容器，跳转仍返回 302（约 1s 内降级到数据库），恢复后命中缓存约 15ms。
- 未对「不存在的短码」写空值缓存，防缓存穿透（布隆过滤器/空值缓存）留作后续优化。

## 页面

启动服务后，浏览器打开 <http://127.0.0.1:8080/> 即可使用：输入长网址点「生成短链」，页面会用 `fetch` 调用 `POST /api/links` 并把返回的短链显示出来。页面文件是 `src/main/resources/static/index.html`，放在这个目录下的 `index.html` 会被 Spring Boot 自动当作首页返回，不需要额外配置。

## 界面预览

![首页截图](docs/screenshot.png)

## 进度

- [x] 项目骨架
- [x] 建表脚本（启动时自动初始化）
- [x] 创建短链 `POST /api/links`
- [x] 短码跳转 `GET /{code}`
- [x] 访问统计
- [x] 简单页面
- [x] Docker Compose 一键启动
- [x] Redis 缓存跳转（含故障降级）

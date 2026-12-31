# Tomcat 10.1 + WAR 部署说明（Ubuntu 22.04）

本说明对应 `v0.1.0`，用于满足课程“在 Linux 服务器配置 Tomcat，把项目打成 WAR 并部署，最终从本地电脑访问”的要求。前端 Vue 构建产物仍在 WAR 内，不需要在服务器安装 Node.js 或 Maven。

已在本地使用 **Apache Tomcat 10.1.63 + JDK 17 + MySQL 8.0.45** 验证：WAR 可部署为根应用，健康检查、登录和受保护接口均正常。

## 1. 部署结构与前提

```text
浏览器
  ├─ 课程验收：http://服务器IP:8080/       （Tomcat 直接提供页面与 /api）
  └─ 正式访问：https://events.example.com/  （Nginx 终止 TLS，再反代到 127.0.0.1:8080）

/opt/tomcat/webapps/ROOT.war
  ├─ 前端静态资源
  └─ Spring Boot 后端接口 /api/**

外部 Tomcat 10.1（tomcat 用户、systemd 管理）
  └─ MySQL 8.0（仅本机 3306，库 campus_event）
```

假设：

- 服务器为 Ubuntu 22.04，具备 sudo 权限的 SSH 用户为 `ubuntu`，公网 IP 写作 `SERVER_IP`。
- 已放行 SSH；课程直连模式还需要放行 `8080`。正式 HTTPS 模式改用 `80`、`443`。
- 下面所有 `SERVER_IP`、`events.example.com`、`you@example.com` 都需要替换为你的真实值。

**不要用 `apt install tomcat9` 或 `tomcat10`。** 旧版 Tomcat 9 使用 `javax.*`，与本项目的 Spring Boot 3 / `jakarta.*` 不兼容；Ubuntu 22.04 默认源也没有适合本项目的 Tomcat 10.1。下面安装 Apache 官方 Tomcat 10.1.x，已验证版本为 `10.1.63`。如果官网已有更新的 10.1.x，可替换版本号，但仍须保持 10.1.x。

## 2. 本地构建 WAR

在项目根目录打开 PowerShell：

```powershell
cd D:\codex\campus-event-platform\frontend
npm ci
npm run build
cd ..\backend
.\mvnw.cmd -DskipTests clean package
```

产物：

```text
backend\target\campus-event-platform.war
```

说明：

- `npm run build` 会把 Vue 构建产物写入 `backend/src/main/resources/static`，随后 Maven 把它们打进 WAR。
- `-DskipTests` 只是为了加快部署打包；需要回归时，按 README 启动本地测试库后运行 `.\mvnw.cmd test`。
- 如果只改了后端 Java 或配置文件，可以不重新执行 `npm ci`、`npm run build`，直接 Maven 打包即可。
- **不要直接把 `campus-event-platform.war` 原样放进 `webapps`。** 那样应用上下文会变成 `/campus-event-platform`，而本项目的页面使用 `/api`、`/assets` 等根路径；必须以 `ROOT.war` 部署为根应用，否则需要修改前端并重新构建。

把 WAR 和 systemd 样例上传到服务器：

```powershell
scp backend\target\campus-event-platform.war ubuntu@SERVER_IP:/tmp/campus-event-platform.war
scp deploy\systemd\tomcat.service.example ubuntu@SERVER_IP:/tmp/tomcat.service
```

## 3. 服务器准备

SSH 登录服务器：

```bash
ssh ubuntu@SERVER_IP
```

安装 JDK 17 和 MySQL 8.0（这里用 JDK 而不是仅 JRE，避免 Tomcat 工具缺少编译器）：

```bash
sudo apt update
sudo apt install -y openjdk-17-jdk-headless mysql-server curl openssl
java -version
mysqld --version
```

创建专用 Tomcat 用户和安装目录：

```bash
sudo groupadd --system tomcat
sudo useradd --system --gid tomcat --home-dir /opt/tomcat \
  --no-create-home --shell /usr/sbin/nologin tomcat
sudo install -d -o root -g tomcat -m 750 /opt/tomcat
```

如果是 2 核 2 GB 且没有 Swap，建议先加 2 GB Swap（已有 Swap 则跳过）：

```bash
free -h
swapon --show

sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## 4. 初始化 MySQL

以下命令请在同一个 SSH 会话中执行，用于生成随机数据库密码和演示口令：

```bash
DB_PASS="$(openssl rand -hex 24)"
DEMO_PASS="$(openssl rand -hex 16)"

printf 'DB_PASSWORD=%s\nAPP_DEMO_PASSWORD=%s\n' "$DB_PASS" "$DEMO_PASS" \
  | sudo tee /root/campus-event-secrets.txt >/dev/null
sudo chmod 600 /root/campus-event-secrets.txt
```

创建业务库和最小权限应用账号。这里同时创建 `localhost` 与 `127.0.0.1` 两个来源，避免 MySQL 主机名解析差异：

```bash
sudo mysql <<SQL
CREATE DATABASE IF NOT EXISTS campus_event
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER 'campus_event_app'@'localhost' IDENTIFIED BY '${DB_PASS}';
CREATE USER 'campus_event_app'@'127.0.0.1' IDENTIFIED BY '${DB_PASS}';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON campus_event.* TO 'campus_event_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON campus_event.* TO 'campus_event_app'@'127.0.0.1';

FLUSH PRIVILEGES;
SQL
```

应用启动时会先通过 Flyway 自动执行数据库迁移（新库建表、旧库按版本升级），并在空库写入演示数据；`ALTER`、`INDEX` 权限用于后续迁移。如果已有旧部署使用过权限较少的账号，升级前需要补授权并先做一次备份。请确认 MySQL 仅监听本机：

```bash
sudo ss -lntp | grep 3306
```

输出应为 `127.0.0.1:3306`；不要将 `3306` 开放给公网。

## 5. 安装 Apache Tomcat 10.1.x

在服务器上下载、校验并解压官方二进制包：

```bash
TOMCAT_VERSION=10.1.63
cd /tmp

curl -fLO "https://archive.apache.org/dist/tomcat/tomcat-10/v${TOMCAT_VERSION}/bin/apache-tomcat-${TOMCAT_VERSION}.tar.gz"
curl -fLO "https://archive.apache.org/dist/tomcat/tomcat-10/v${TOMCAT_VERSION}/bin/apache-tomcat-${TOMCAT_VERSION}.tar.gz.sha512"
sha512sum -c "apache-tomcat-${TOMCAT_VERSION}.tar.gz.sha512"

sudo tar -xzf "/tmp/apache-tomcat-${TOMCAT_VERSION}.tar.gz" \
  -C /opt/tomcat --strip-components=1 --no-same-owner
```

将目录和文件权限收紧，只给运行期间需要写入的目录写权限：

```bash
sudo chown -R root:tomcat /opt/tomcat
sudo find /opt/tomcat -type d -exec chmod 750 {} +
sudo find /opt/tomcat -type f -exec chmod 640 {} +
sudo find /opt/tomcat/bin -maxdepth 1 -name '*.sh' -exec chmod 750 {} +
sudo chmod -R g+w /opt/tomcat/logs /opt/tomcat/temp /opt/tomcat/work /opt/tomcat/webapps
sudo install -d -o tomcat -g tomcat -m 750 /opt/tomcat/conf/Catalina/localhost
```

说明：Tomcat 启动时会检查 `conf/Catalina/localhost`，systemd 样例也把 `/opt/tomcat/conf/Catalina` 加入了 `ReadWritePaths`；缺少这一步时，在 `ProtectSystem=strict` 下日志会出现 `Unable to create directory for deployment`。

删除 Tomcat 自带示例和管理后台，避免无用的公网入口：

```bash
sudo find /opt/tomcat/webapps -mindepth 1 -maxdepth 1 -exec rm -rf -- {} +
```

我们通过 systemd 启停 Tomcat，不需要 Tomcat 的 8005 关闭端口，禁用它并保留一份原始配置备份：

```bash
sudo cp /opt/tomcat/conf/server.xml /opt/tomcat/conf/server.xml.orig
sudo sed -i 's/<Server port="8005" shutdown="SHUTDOWN">/<Server port="-1" shutdown="SHUTDOWN">/' /opt/tomcat/conf/server.xml
grep -n '<Server ' /opt/tomcat/conf/server.xml
```

最后一行应显示 `<Server port="-1" shutdown="SHUTDOWN">`。

## 6. 配置应用环境变量和 systemd

创建仅 root 和 tomcat 组可读的环境文件：

```bash
sudo install -d -o root -g tomcat -m 750 /etc/campus-event
sudo tee /etc/campus-event/app.env >/dev/null <<EOF
DB_URL=jdbc:mysql://127.0.0.1:3306/campus_event?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false&rewriteBatchedStatements=true
DB_USERNAME=campus_event_app
DB_PASSWORD=${DB_PASS}
DB_POOL_SIZE=5
APP_SEED_ENABLED=true
APP_DEMO_PASSWORD=${DEMO_PASS}
SESSION_COOKIE_SECURE=false
EOF
sudo chown root:tomcat /etc/campus-event/app.env
sudo chmod 640 /etc/campus-event/app.env
```

此时是课程直连 HTTP 模式的配置，`SESSION_COOKIE_SECURE=false`；正式切换到 HTTPS 时会在第 8 节改为 `true`。

`APP_DEMO_PASSWORD` 只在数据库为空、首次初始化时生效；修改环境变量不会修改已经初始化的账号口令。当前版本没有公开注册和管理员用户管理界面，因此初次演示应保持 `APP_SEED_ENABLED=true`。演示口令保存在服务器的 `/root/campus-event-secrets.txt`。

安装并启动 systemd 服务：

```bash
sudo install -m 644 /tmp/tomcat.service /etc/systemd/system/tomcat.service
sudo systemctl daemon-reload
sudo systemctl enable --now tomcat
```

确认 JVM 内存参数没有超过机器预算。样例中的参数是：

```text
-Xms128m -Xmx384m -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=96m -Duser.timezone=Asia/Shanghai
```

## 7. 部署 WAR 并验收（课程演示模式）

将上传的 WAR 安装为 `ROOT.war`：

```bash
sudo install -o tomcat -g tomcat -m 640 /tmp/campus-event-platform.war /opt/tomcat/webapps/ROOT.war
sudo systemctl restart tomcat
```

查看日志，确认部署完成：

```bash
sudo systemctl status tomcat --no-pager
sudo journalctl -u tomcat -n 120 --no-pager
```

日志中应能看到 `Starting CampusEventApplication`、`Started CampusEventApplication` 以及 Tomcat 的 `Deployment of web application archive ... ROOT.war has finished`。首次启动还会出现演示数据初始化日志。

在本机检查：

```bash
curl -fsS http://127.0.0.1:8080/api/health
```

预期返回类似：

```json
{"status":"UP","database":"UP","time":"..."}
```

### 从自己的电脑访问

课程验收阶段，直接使用 Tomcat 的 `8080` 端口：

1. 在云服务器安全组中放行 TCP `8080`，来源尽量限制为你当前网络的公网 IP；不要把 MySQL `3306` 放行到公网。
2. 如果 Ubuntu 启用了 UFW，执行 `sudo ufw status` 查看；若处于 active，执行 `sudo ufw allow 8080/tcp`。
3. 浏览器打开：

   ```text
   http://SERVER_IP:8080/
   ```

4. 查看演示口令并登录，例如学生账号 `student1`：

   ```bash
   sudo cat /root/campus-event-secrets.txt
   ```

5. 验证登录、推荐页加载、刷新页面、退出再登录。Tomcat 日志中应出现 Spring Boot 的启动和请求记录。

该模式使用明文 HTTP，`SESSION_COOKIE_SECURE=false`，仅适合课程验收和临时演示；不要正式公开，也不要录入真实学生信息。

### 7.1 没有域名时：用 Nginx 80 端口提供 HTTP 访问

如果 80 端口已放行、但还没有域名，可以保留 Tomcat 只监听本机，由 Nginx 的 80 端口反向代理。这种方式仍然是由 Tomcat 提供 WAR 和全部应用逻辑，只是公网入口从 8080 改成 80。

先确保已按第 8.1 节把 Tomcat 的 Connector 改成 `address="127.0.0.1"` 并重启，然后执行：

```bash
sudo apt install -y nginx
sudo install -m 644 /tmp/campus-event-http-ip.conf /etc/nginx/sites-available/campus-event
sudo ln -sfn /etc/nginx/sites-available/campus-event /etc/nginx/sites-enabled/campus-event
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t
sudo systemctl enable --now nginx
sudo systemctl reload nginx
```

其中 `/tmp/campus-event-http-ip.conf` 是上传后的 [HTTP 反代样例](../deploy/nginx/campus-event-http-ip.conf.example)。确认安全组只放行 80/443 和 SSH，不要把 8080 或 3306 暴露到公网，然后从本地浏览器访问：

```text
http://SERVER_IP/
```

这是明文 HTTP 的课程演示模式，`SESSION_COOKIE_SECURE=false`。以后有域名时应按第 8 节切换 HTTPS，并把 `SESSION_COOKIE_SECURE` 改为 `true`。

## 8. 可选：Nginx + HTTPS 正式访问

正式公网访问时，让 Tomcat 只监听本机回环，HTTPS 由 Nginx 终止。

前提：

- 准备一个域名，A 记录指向 `SERVER_IP`，并等待 DNS 生效。
- 中国大陆地域服务器上的域名需完成 ICP 备案；未备案可能无法正常使用 80/443。
- 安全组放行 TCP `80`、`443`；如使用 UFW，执行 `sudo ufw allow 'Nginx Full'`。完成后移除公网 `8080`。

### 8.1 让 Tomcat 只监听 127.0.0.1

```bash
sudo sed -i 's/<Connector port="8080" protocol="HTTP\/1.1"/<Connector port="8080" address="127.0.0.1" protocol="HTTP\/1.1"/' /opt/tomcat/conf/server.xml
grep -n 'Connector port="8080"' /opt/tomcat/conf/server.xml
sudo systemctl restart tomcat
```

确认 `8080` 只绑定回环（输出中应为 `127.0.0.1:8080`）：

```bash
sudo ss -lntp | grep 8080
```

### 8.2 申请证书并启用 Nginx

```bash
sudo apt install -y nginx certbot
DOMAIN=events.example.com
EMAIL=you@example.com

sudo install -d -m 755 /var/www/certbot
sudo tee /etc/nginx/sites-available/campus-event >/dev/null <<EOF
server {
    listen 80;
    listen [::]:80;
    server_name ${DOMAIN};
    location /.well-known/acme-challenge/ { root /var/www/certbot; }
}
EOF

sudo ln -sfn /etc/nginx/sites-available/campus-event /etc/nginx/sites-enabled/campus-event
sudo nginx -t
sudo systemctl enable --now nginx
sudo systemctl reload nginx

sudo certbot certonly --webroot -w /var/www/certbot \
  -d "$DOMAIN" --email "$EMAIL" --agree-tos --no-eff-email
```

把仓库里的 [Nginx 样例](../deploy/nginx/campus-event.conf.example) 上传到服务器的 `/tmp/campus-event.conf`，然后替换域名并启用：

```bash
sudo install -m 644 /tmp/campus-event.conf /etc/nginx/sites-available/campus-event
sudo sed -i "s/events\.example\.top/${DOMAIN}/g" /etc/nginx/sites-available/campus-event
sudo nginx -t
sudo systemctl reload nginx
```

样例已经使用兼容 Ubuntu 22.04 自带 Nginx 1.18 的 HTTP/2 写法，同时保留 ACME 验证路径和 80 → 443 跳转。

最后打开 Cookie Secure 并重启 Tomcat：

```bash
sudo sed -i 's/^SESSION_COOKIE_SECURE=.*/SESSION_COOKIE_SECURE=true/' /etc/campus-event/app.env
sudo systemctl restart tomcat
```

验证：

```bash
curl -I "http://${DOMAIN}"
curl -fsS "https://${DOMAIN}/api/health"
sudo certbot renew --dry-run
```

浏览器访问 `https://events.example.com/`。此时不要把 `8080` 再开回公网。

如果登录接口返回成功但随后请求仍是 401，检查：是否正在用 `http://` 访问而 `SESSION_COOKIE_SECURE=true`。正式模式必须使用 HTTPS；临时演示可将该值改回 `false` 并重启 Tomcat。

## 9. 日志、备份、更新与回滚

### 日志

```bash
sudo journalctl -u tomcat -f
sudo journalctl -u tomcat -n 200 --no-pager
```

Tomcat 自身的日志位于 `/opt/tomcat/logs/`；应用日志通常同时出现在 systemd journal 和 Tomcat 日志中。

### 备份数据库

```bash
sudo install -d -m 700 /var/backups/campus-event
sudo sh -c 'mysqldump --single-transaction --routines --triggers campus_event | gzip > /var/backups/campus-event/campus_event-$(date +%F-%H%M).sql.gz'
```

至少把一份备份下载到服务器之外，并定期演练恢复。若需要自动备份，可将上述命令配置为 root 的 cron 或 systemd timer。

### 更新 WAR

每次更新前保留上一个 WAR，并确保它不在 `webapps` 目录中（否则 Tomcat 会把它也当成一个应用部署）：

```bash
sudo install -d -m 750 -o root -g root /opt/campus-event/backup
sudo systemctl stop tomcat
sudo cp -a /opt/tomcat/webapps/ROOT.war /opt/campus-event/backup/ROOT.war.previous
sudo rm -rf /opt/tomcat/webapps/ROOT /opt/tomcat/webapps/ROOT.war
sudo install -o tomcat -g tomcat -m 640 /tmp/campus-event-platform.war /opt/tomcat/webapps/ROOT.war
sudo systemctl start tomcat
```

随后检查健康接口和日志。首次启动/重新部署可能需要十几秒。

回滚：

```bash
sudo systemctl stop tomcat
sudo rm -rf /opt/tomcat/webapps/ROOT /opt/tomcat/webapps/ROOT.war
sudo install -o tomcat -g tomcat -m 640 /opt/campus-event/backup/ROOT.war.previous /opt/tomcat/webapps/ROOT.war
sudo systemctl start tomcat
```

当前版本由 Flyway 在启动时执行迁移；`V2__notifications_and_activity_location.sql` 只新增活动地点/咨询方式两列和 `notification` 表，旧 WAR 在新结构上仍可运行。后续版本若包含不兼容的结构变更，回滚代码前必须先确认数据库结构兼容并准备好备份。

站内提醒扫描默认每 5 分钟执行一次（`app.reminders.interval-ms`），按当前单实例部署设计；若以后改为多实例，需要使用共享调度/任务表或只在一个实例上启用 `APP_REMINDERS_ENABLED=true`。提醒不会发送邮件或短信。

## 10. 常见问题

| 现象 | 排查方向 |
| --- | --- |
| `http://SERVER_IP:8080/` 出现 Tomcat 默认页 | 没有部署 `ROOT.war`，或旧进程/旧目录仍在。检查 `/opt/tomcat/webapps/ROOT.war` 与 Tomcat 日志 |
| 访问 `/campus-event-platform/` 404 | 本项目以 `ROOT.war` 部署，根路径才是 `/`；不要用 WAR 文件名拼路径 |
| Tomcat 启动报 `ClassNotFoundException: jakarta.servlet.*` 或 `NoSuchMethodError` | 用错 Tomcat 大版本。必须安装官方 Tomcat 10.1.x；不要使用 Tomcat 9 或 10.0 |
| 应用启动报数据库连接失败 | 检查 `/etc/campus-event/app.env`、MySQL 服务、`127.0.0.1:3306` 监听和 `campus_event_app` 授权 |
| 登录返回 200，随后接口全是 401 | HTTP/HTTPS 与 `SESSION_COOKIE_SECURE` 不匹配；正式 HTTPS 设为 `true`，临时 HTTP 演示设为 `false` 后重启 Tomcat |
| 8080 端口已被占用 | 如果之前部署过单 JAR 的 `campus-event.service`，先 `sudo systemctl disable --now campus-event`；用 `sudo ss -lntp \| grep 8080` 定位占用进程 |
| 日志出现权限错误或无法写入 `work`/`logs` | 核对 `/opt/tomcat` 属主为 `root:tomcat`，运行期目录 `logs/temp/work/webapps` 对 `tomcat` 组可写 |
| 部署后静态页面空白或 `/assets` 404 | 本地构建后没有重新打包 WAR，或没有以 `ROOT.war` 部署；按第 2、7 节重做 |

部署完成后，建议从自己的电脑和手机网络各访问一次，验证登录、刷新、报名/取消和退出，并确认 `http://SERVER_IP:3306` 不可达、旧 JAR 服务已停用。

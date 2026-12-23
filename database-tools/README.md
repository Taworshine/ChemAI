# ChemAI 团队数据库备份包（私有）

本文件夹用于小组内部私下分享，**不要上传到公开 GitHub 或公开网盘**。

## 文件

- `mind_empower_backup.sql`：MySQL 业务数据库，共 22 张表。
- `neo4j.dump`：Neo4j 知识图谱数据库。
- `import-mysql.bat`：MySQL 一键导入脚本。
- `import-neo4j.bat`：Neo4j 一键导入脚本。
- `SHA256SUMS.txt`：文件完整性校验值。

## 导入步骤

### 1. MySQL

保持 MySQL 8.0 运行，双击 `import-mysql.bat`，按提示操作。

如果脚本提示找不到 MySQL，在命令提示符中执行：

```bat
import-mysql.bat "自己的mysql.exe完整路径"
```

### 2. Neo4j

完全停止 Neo4j，在命令提示符中执行：

```bat
import-neo4j.bat "自己的Neo4j安装根目录"
```

导入会覆盖同名 `neo4j` 数据库，已有数据必须先备份。成功后再启动 Neo4j。

### 3. 配置并运行项目

在项目的 `backend/mind-server/src/main/resources/application.yml` 中填写本机 MySQL 和 Neo4j 密码，然后按照最终版本运行说明启动项目。

详细说明见仓库中的 `docs/11-团队数据库备份导入说明.md`。

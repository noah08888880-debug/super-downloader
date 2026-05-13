# 超级下载器

[![Python version](https://img.shields.io/pypi/pyversions/douyin-mcp-server.svg)](https://pypi.org/project/douyin-mcp-server/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

抖音/B站/小红书视频无水印下载，AI 语音转文字，支持 Android / WebUI / MCP / CLI。

![WebUI 界面预览](douyin-video.png)

## 功能特性

- 🎬 **无水印下载** — 抖音、B站、小红书全平台支持
- 🎙️ **AI 语音识别** — 硅基流动 SenseVoice 自动提取文案
- 📱 **Android App** — Jetpack Compose 原生应用，手机端直接使用
- 🌐 **WebUI** — 浏览器界面，开箱即用
- 🔌 **MCP 集成** — 支持 Claude Desktop 等 AI 应用
- 📑 **大文件处理** — 自动分段处理超长音频

---

## 使用方式

| 方式 | 适用场景 |
|------|----------|
| [**Android App**](#-android-app) | 手机用户 |
| [**WebUI**](#-webui) | 电脑浏览器，最简单 |
| [**MCP Server**](#-mcp-server) | Claude Desktop 用户 |
| [**命令行**](#-命令行) | 开发者 / 批量处理 |

---

## 📱 Android App

直接在手机上使用，无需电脑。

### 下载安装

前往 [Releases](https://github.com/noah08888880-debug/super-downloader/releases) 下载 APK，安装后即可使用。

### 功能

- 粘贴分享链接，自动识别平台（抖音/B站/小红书）
- 视频信息解析 & 无水印下载
- 音频提取 & AI 语音转文字
- 下载历史管理

### 自行构建

```bash
cd android
./gradlew assembleDebug
```

---

## 🌐 WebUI

浏览器打开即可使用。

### 快速开始

```bash
git clone https://github.com/noah08888880-debug/super-downloader.git
cd super-downloader

# 安装依赖
uv sync

# 启动服务
uv run python web/app.py
```

打开浏览器访问 **http://localhost:8080**

### 配置 API Key

两种方式：

**浏览器内配置（推荐）**：打开页面 → 点击「API 未配置」→ 输入 API Key

**环境变量**：

```bash
export API_KEY="sk-xxxxxxxxxxxxxxxx"
uv run python web/app.py
```

> 获取免费 API Key：[硅基流动](https://cloud.siliconflow.cn/i/TxUlXG3u)（新用户有免费额度）

---

## 🚀 MCP Server

在 Claude Desktop 中使用。

### 配置

```json
{
  "mcpServers": {
    "douyin-mcp": {
      "command": "uvx",
      "args": ["douyin-mcp-server"],
      "env": {
        "API_KEY": "sk-xxxxxxxxxxxxxxxx"
      }
    }
  }
}
```

### 可用工具

| 工具名 | 功能 | 需要 API |
|--------|------|:--------:|
| `parse_douyin_video_info` | 解析视频信息 | 否 |
| `get_douyin_download_link` | 获取下载链接 | 否 |
| `extract_douyin_text` | 提取视频文案 | 是 |

---

## 🛠️ 命令行

### 安装

```bash
git clone https://github.com/noah08888880-debug/super-downloader.git
cd super-downloader
uv sync
```

### 用法

```bash
# 获取视频信息
uv run python douyin-video/scripts/douyin_downloader.py -l "分享链接" -a info

# 下载无水印视频
uv run python douyin-video/scripts/douyin_downloader.py -l "分享链接" -a download -o ./videos

# 提取文案（需 API_KEY）
export API_KEY="sk-xxx"
uv run python douyin-video/scripts/douyin_downloader.py -l "分享链接" -a extract -o ./output
```

### 输出格式

```
output/
└── 7600361826030865707/
    ├── transcript.md
    └── *.mp4
```

---

## 环境要求

| 依赖 | 说明 | 安装 |
|------|------|------|
| uv | Python 包管理 | `curl -LsSf https://astral.sh/uv/install.sh \| sh` |
| Python | 3.10+ | `uv python install 3.12` |
| FFmpeg | 音视频处理 | `brew install ffmpeg` / `apt install ffmpeg` |

---

## 免责声明

- 本项目仅供学习和研究使用
- 使用者需遵守相关法律法规
- 禁止用于侵犯知识产权的行为

---

## 许可证

Apache License 2.0

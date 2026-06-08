# Speedetec App

Android 应用：使用自训练的语音检测模型做 VAD（Voice Activity Detection），检测到说话后自动录音，离线转写为文字，并对聊天场景分类。

## 整体流程

```
麦克风持续采集
    ↓
每 ~0.5s 用 1s 音频窗口做梅尔频谱
    ↓
ONNX 语音检测模型 (speech / noise)
    ↓
连续检测到说话 → 开始录音
静音 ~3s → 停止录音
    ↓
Vosk 离线 ASR 转文字
    ↓
关键词场景分类 → 保存到本地数据库 → 列表展示
```

## 项目结构

| 模块 | 说明 |
|------|------|
| `audio/SpeechDetector` | 加载 `assets/voice_model.onnx`，与训练脚本参数对齐 |
| `audio/VadRecorder` | 检测→录音状态机 |
| `service/ListeningService` | 前台服务，后台持续监听 |
| `speech/OnDeviceAsr` | Vosk 离线中文转写 |
| `classification/SceneClassifier` | 离线场景分类（可替换为 TFLite 文本模型） |

## 模型部署

### 1. 语音检测模型（必需，已复制）

来自 `D:\make_money\speech_detection`：

```powershell
Copy-Item "D:\make_money\speech_detection\my_models\voice_model.onnx" `
  "D:\make_money\speedetec_app\app\src\main\assets\voice_model.onnx"
```

训练侧预处理：16kHz、64 梅尔、与 `test.py` 中 `process_audio` 一致。

### 2. Vosk 中文 ASR 模型（转写必需）

1. 下载 [vosk-model-small-cn-0.22](https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip)（约 42MB）
2. 解压后将整个文件夹放到：

```
app/src/main/assets/vosk-model-small-cn/
```

目录内应包含 `am/final.mdl`、`graph/` 等文件。

## 构建与运行

1. 用 **Android Studio** 打开 `D:\make_money\speedetec_app`
2. 连接真机（推荐，模拟器麦克风体验较差）
3. 授予 **麦克风** 和 **通知** 权限
4. Run `app`

首次启动会自动开启前台监听；也可在界面开关控制。

## 场景分类

当前为关键词规则（`SceneClassifier.kt`），默认类别：

- 工作沟通、购物消费、学习讨论、日常闲聊、其他

后续可替换为自训练的文本分类 TFLite 模型。

## 与 speech_detection 项目的关系

| speech_detection | speedetec_app |
|------------------|---------------|
| `VoiceCNN` 训练 / 导出 ONNX | `SpeechDetector` 加载 ONNX 推理 |
| `best_voice_model.pt` | 需先 `export_onnx.py` 导出 |
| 梅尔频谱 + 16kHz | `MelSpectrogram.kt` 对齐实现 |

## 后续可优化

- [ ] 导出带 `dynamic_axes` 的 ONNX，支持更灵活的窗口长度
- [ ] 将 VAD 改为更细粒度的流式窗口，降低起录延迟
- [ ] 用 TFLite 替换关键词场景分类
- [ ] 录音回放、导出、搜索

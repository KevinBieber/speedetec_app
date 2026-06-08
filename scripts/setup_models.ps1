# 将 speech_detection 导出的 ONNX 模型复制到 App assets
$src = "D:\make_money\speech_detection\my_models\voice_model.onnx"
$dstDir = "$PSScriptRoot\..\app\src\main\assets"
$dst = "$dstDir\voice_model.onnx"

if (-not (Test-Path $src)) {
    Write-Error "找不到 $src ，请先在 speech_detection 中运行 export_onnx.py"
    exit 1
}

New-Item -ItemType Directory -Force -Path $dstDir | Out-Null
Copy-Item $src $dst -Force
Write-Host "已复制语音检测模型 -> $dst"

Write-Host ""
Write-Host "Vosk ASR 模型需手动下载："
Write-Host "  https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip"
Write-Host "解压到: app\src\main\assets\vosk-model-small-cn\"

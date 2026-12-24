# AI 肤质分析服务（免费本地方案）

这是“校园健康护肤物联网智能管理平台”的 AI 肤质检测服务，优先使用 OpenCV YuNet
人脸检测，模型不可用时自动回退到 Haar，再通过肤色/纹理特征分析，全部本地运行：

- 免费、无需注册 API Key、无需联网
- 自动识别人脸并分析肤质类型（油性 / 干性 / 中性 / 混合性 / 敏感性）
- 输出出油、水分、敏感、痘痘、泛红、毛孔、黑眼圈指数和护肤建议
- 输出图片亮度、模糊度、人脸占比、检测器版本和拍摄质量提示

## 安装与启动

```bash
cd ai-service
pip install -r requirements.txt
python app.py
```

服务默认监听 `http://127.0.0.1:5001`。

本机计划任务使用无控制台窗口的生产 WSGI 方式启动：

```powershell
pythonw.exe -m waitress --host=127.0.0.1 --port=5001 app:app
```

这样不会弹出 Flask 开发服务器窗口，也不会显示“development server”的警告。

## 接口

`POST /skin/analyze`

请求体为图片原始字节（`application/octet-stream`），返回 JSON：

```json
{
  "face_detected": true,
  "detector": "opencv-yunet",
  "score_version": "heuristic-v2",
  "image_quality": {
    "quality_score": 92,
    "brightness": 128.4,
    "blur_variance": 112.3,
    "face_ratio": 0.24,
    "face_count": 1,
    "warnings": []
  },
  "skin_type": "混合性",
  "skin_score": 78,
  "oil_score": 62,
  "moisture_score": 55,
  "sensitivity_score": 30,
  "acne_score": 22,
  "redness_score": 18,
  "pores_score": 35,
  "dark_circle_score": 40,
  "advice": ["..."],
  "message": "ok"
}
```

`GET /health` 用于健康检查。

运行图片集评估：

```powershell
python ..\scripts\evaluate-skin-images.py
```

报告默认写入 `backup/skin-detection-report.json`。

## 说明

- 检测结果基于图像特征启发式算法，适合作为毕设演示；YuNet 只提升人脸定位稳定性，不代表医学级肤质诊断。
- 如果想接云端免费额度，可选百度智能云人脸检测（有免费 QPS/次数），但它的免费接口主要返回年龄、颜值、人脸属性，并不直接输出“肤质类型”，所以本项目采用本地方案实现真正可演示的肤质分析闭环。

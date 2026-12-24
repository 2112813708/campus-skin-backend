# -*- coding: utf-8 -*-
"""AI 肤质分析 HTTP 服务。

启动方式：
    pip install -r requirements.txt
    python app.py

默认监听 http://127.0.0.1:5001
"""

from flask import Flask, jsonify, request

import analyzer
import os

app = Flask(__name__)


@app.route("/health", methods=["GET"])
def health():
    return jsonify({
        "status": "ok",
        "detector": "opencv-yunet-with-haar-fallback",
        "yunet_model_ready": analyzer.YUNET_MODEL.exists(),
        "model_path": str(analyzer.YUNET_MODEL),
    })


@app.route("/skin/analyze", methods=["POST"])
def analyze():
    image_bytes = request.get_data()
    result = analyzer.analyze_face_bytes(image_bytes)
    return jsonify(result)


if __name__ == "__main__":
    # 只监听本机，避免暴露给外网。
    host = os.getenv("AI_HOST", "127.0.0.1")
    port = int(os.getenv("AI_PORT", "5001"))
    app.run(host=host, port=port, threaded=True)

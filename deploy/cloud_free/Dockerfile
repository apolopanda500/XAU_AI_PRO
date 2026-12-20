# syntax=docker/dockerfile:1
# Gateway XAU_AI_PRO em modo nuvem standalone (sem terminal MT5).
# Escuta em 0.0.0.0:9027 dentro do container; o compose publica so em
# 127.0.0.1:9027 no host e o cloudflared expoe o tunel.
FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    XAU_CLOUD_STANDALONE=1 \
    XAU_GATEWAY_HOST=0.0.0.0 \
    XAU_GATEWAY_PORT=9027 \
    XAU_AUTH_DB=/app/Data/auth.sqlite3

WORKDIR /app

RUN useradd --create-home --uid 10001 xau \
    && mkdir -p /app/Data /app/Logs \
    && chown -R xau:xau /app

# Dependencias do gateway + base cientifica usada por ai_inference/pandas.
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt numpy pandas joblib scikit-learn

# Apenas o necessario para o gateway; modelos .pkl nao vao na imagem.
COPY backend ./backend
COPY Python ./Python
COPY app ./app

RUN chown -R xau:xau /app
USER xau

EXPOSE 9027

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:9027/api/auth/ping', timeout=4)" || exit 1

CMD ["python", "-m", "backend.fastapi_gateway"]

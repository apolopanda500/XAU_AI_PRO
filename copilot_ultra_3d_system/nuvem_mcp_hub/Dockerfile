FROM python:3.11-slim

ENV PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

WORKDIR /app

COPY requirements.txt requirements-heavy.txt ./
RUN pip install -r requirements.txt -r requirements-heavy.txt

COPY . .

# Render/Koyeb injetam a variavel PORT; localmente cai em 8000.
# Precisa ser shell form para o ${PORT} ser expandido em runtime.
CMD ["sh", "-c", "uvicorn cloud_copilot_hub:app --host 0.0.0.0 --port ${PORT:-8000}"]

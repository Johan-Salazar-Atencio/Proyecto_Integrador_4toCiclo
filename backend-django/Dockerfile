# Imagen de produccion de Django (motor IA + API del panel admin). Se construye desde la RAIZ del repo:
#   docker build -f backend-django/Dockerfile .
FROM python:3.12-slim
ENV PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 PYTHONIOENCODING=utf-8
WORKDIR /app
COPY backend-django/requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt gunicorn==23.0.0
COPY backend-django/ .
ENV STORAGE_IMAGES_DIR=/data/images
EXPOSE 8000
# timeout 90 s: una identificacion puede tardar hasta 60 s (WebUI 15 s + Gemini 45 s)
CMD ["gunicorn", "config.wsgi:application", "--bind", "0.0.0.0:8000", "--workers", "3", "--timeout", "90", "--access-logfile", "-"]

# Producción — novaShop

Pipeline de deploy a un VPS con Docker Compose: **Postgres + backend (Spring Boot) + Caddy (frontend estático + proxy `/api` + HTTPS automático)**.

## 1. Provisión del VPS (Ubuntu 22+)

```bash
ssh root@TU_VPS
# instalar docker compose plugin
curl -fsSL https://get.docker.com | sh

# crear usuario de deploy (opcional pero recomendado)
adduser deploy && usermod -aG docker deploy
mkdir -p /opt/novashop && chown deploy:deploy /opt/novashop
```

## 2. Clonar el repo y preparar `.env`

```bash
# con GitHub (agrega la llave pública del VPS a los deploy keys del repo)
su - deploy
git clone git@github.com:alexvilla01/novaShop.git /opt/novashop
cd /opt/novashop/deploy
cp .env.example .env
nano .env   # rellena DOMAIN, POSTGRES_PASSWORD, NS_ADMIN_PASSWORD_HASH, NS_ADMIN_SECRET, NS_WA_PHONE
```

Generadores:

```bash
openssl rand -base64 24      # POSTGRES_PASSWORD
openssl rand -hex 32         # NS_ADMIN_SECRET
# hash bcrypt de la contraseña admin (elige una):
python3 -c 'import bcrypt;print(bcrypt.hashpw("TU_PASSWORD".encode(),bcrypt.gensalt()).decode())'
# o: node -e "require('bcryptjs').hash('TU_PASSWORD',10).then(console.log)"
```

## 3. DNS

Apunta un record `A` del dominio (ej. `store.novashop.mx`) a la IP del VPS. Caddy emite y renueva el certificado automáticamente al arrancar con esa `DOMAIN`.

## 4. Primer arranque

```bash
cd /opt/novashop
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
curl http://localhost/api/health   # {"status":"UP"}
```

- Sitemap/robots (`frontend/public/sitemap.xml`) usan placeholder `https://store.novashop.mx` — actualízales al dominio real y re-deploya.

## 5. CI/CD (cada push a `main`)

`.github/workflows/deploy.yml` entra por SSH al VPS (secrets: `SSH_HOST`, `SSH_USER`, `SSH_KEY`, `PROJECT_DIR`) y hace:

```
git fetch origin main && git reset --hard origin/main
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build backend web
```

El `.env` vive SOLO en el VPS (nunca en el repo). Para añadir los secrets:

```bash
gh secret set SSH_HOST ...; gh secret set SSH_USER ...; gh secret set SSH_KEY < llave.pem; gh secret set PROJECT_DIR -b "/opt/novashop"
```

## 6. Cuenta admin

- Panel: `https://TU_DOMINIO/admin/login` con `NS_ADMIN_USER` + contraseña cuyo hash es `NS_ADMIN_PASSWORD_HASH`.
- Para cambiarla: genera un hash nuevo, edita `NS_ADMIN_PASSWORD_HASH` en `deploy/.env` y `docker compose ... up -d backend` (recrea con nueva env).

## 7. Panel de control: Shopify y Meta

El panel (`/admin/confirmar`, `/admin/despacho`, `/admin/rentabilidad`) recibe los pedidos de la tienda Shopify. novaShop **solo lee** de Shopify y Meta; nunca crea, modifica ni pausa nada allí (constitución v1.1.0).

1. **App de Shopify**: crea una app personalizada para tu tienda con un único permiso de Admin API: lectura de pedidos (`read_orders`). Copia:
   - el token de acceso → `NS_SHOPIFY_ADMIN_TOKEN` (solo lo usa el botón "Sincronizar"),
   - el secreto de la app (firma de webhooks) → `NS_SHOPIFY_WEBHOOK_SECRET`,
   - el dominio `xxx.myshopify.com` → `NS_SHOPIFY_STORE`.
2. **Webhooks** (formato JSON) hacia `https://TU_DOMINIO/api/webhooks/shopify/orders` para los temas `orders/create`, `orders/updated` y `orders/cancelled`. Las peticiones sin firma válida se rechazan con 401.
3. **Parámetros de URL en los anuncios de Meta** (nivel anuncio → "Parámetros de URL"), para atribuir cada pedido a su campaña y anuncio:

   ```
   utm_source=facebook&utm_medium=paid&utm_campaign={{campaign.id}}&utm_term={{adset.id}}&utm_content={{ad.id}}
   ```

4. **Pago contra entrega**: con el primer pedido de prueba revisa en el panel si quedó como "contra entrega". Si no, añade el nombre exacto de la pasarela que muestra Shopify a `NS_SHOPIFY_COD_GATEWAYS`.

**Datos personales (Ley 1581 de 2012)**:

- **Qué se guarda y para qué**: nombre, teléfono y dirección del cliente de cada pedido de Shopify, solo para confirmarlo por WhatsApp y seguir su entrega. Los pedidos de la tienda propia no guardan datos del cliente (se cierran por WhatsApp). La política de tratamiento de datos de la tienda debe cubrir este uso.
- **Logs**: ningún log del backend escribe nombre, teléfono ni dirección. Los errores inesperados se registran con la clase y la traza, sin el mensaje, porque los errores de Postgres pueden copiar la fila (`Failing row contains ...`). No actives el log de SQL (`spring.jpa.show-sql` o `org.hibernate.SQL`) en producción.
- **Retención**: el cuerpo crudo de cada webhook de Shopify se guarda 30 días para depuración; una tarea diaria (3:30 Bogotá) lo borra y conserva solo el id para seguir descartando duplicados.
- **Importaciones**: los resúmenes de Dropi y Meta muestran números de fila y de pedido, nunca nombres ni teléfonos. Los archivos subidos no se guardan; solo su huella SHA-256.
- **Acceso**: todo `/api/admin/ops/**` exige la sesión de administrador; el único endpoint público nuevo es el webhook, que exige firma HMAC.

## Rollback

```bash
cd /opt/novashop && git log --oneline -5     # elegir commit bueno
git reset --hard <commit>   && docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build backend web
```

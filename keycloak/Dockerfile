# Keycloak para Antel (KC-AN): el realm carga-uy viene dentro de la imagen.
# En el primer arranque lo importa; si el realm ya existe en la base, no lo pisa.
FROM quay.io/keycloak/keycloak:26.0.7

COPY realm-carga-uy.json /opt/keycloak/data/import/realm-carga-uy.json

# Modo producción. La configuración (base, hostname, proxy) va por variables de entorno.
CMD ["start", "--import-realm"]
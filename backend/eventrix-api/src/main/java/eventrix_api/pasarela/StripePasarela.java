package eventrix_api.pasarela;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Stripe Connect por API REST (sin SDK): cuentas Express, Checkout con comision de plataforma
 * (destination charge + application_fee_amount) y webhooks firmados.
 * Credenciales SOLO por variables de entorno: STRIPE_SECRET_KEY y STRIPE_WEBHOOK_SECRET.
 */
@Component
public class StripePasarela implements PasarelaPago {

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${stripe.secret-key:}") private String claveSecreta;
    @Value("${stripe.webhook-secret:}") private String secretoWebhook;
    @Value("${stripe.api-base:https://api.stripe.com}") private String apiBase;
    @Value("${stripe.connect-country:US}") private String paisCuentas;
    @Value("${stripe.permitir-produccion:false}") private boolean permitirProduccion;
    @Value("${stripe.app-url:http://localhost:5173}") private String appUrl;
    @Value("${stripe.tolerancia-firma-segundos:300}") private long toleranciaSegundos;
    @Value("${stripe.version-v2:2026-12-16.preview}") private String versionV2;

    /** Versiones de la API v2 que se prueban en orden (la primera es la configurada). */
    private String[] versionesV2() {
        return new String[]{versionV2, "2026-11-18.preview", "2025-07-30.preview"};
    }

    /** Llamada JSON a la API v2 de Stripe (Accounts v2 / Account Links v2). */
    private JsonNode llamarV2(String metodo, String ruta, String cuerpoJson, String idempotencia) {
        exigirListo();
        PasarelaException ultimo = null;
        for (String version : versionesV2()) {
            try {
                HttpRequest.Builder b = HttpRequest.newBuilder().timeout(Duration.ofSeconds(25))
                        .uri(URI.create(apiBase + ruta))
                        .header("Authorization", "Bearer " + claveSecreta)
                        .header("Stripe-Version", version);
                if ("POST".equals(metodo)) {
                    b.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(cuerpoJson));
                    if (idempotencia != null) b.header("Idempotency-Key", idempotencia + "-" + version);
                } else {
                    b.GET();
                }
                HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
                JsonNode nodo = json.readTree(r.body());
                if (r.statusCode() / 100 != 2) {
                    String msg = nodo.path("error").path("message").asText("Error de la pasarela de pagos.");
                    ultimo = new PasarelaException("Stripe: " + msg, r.statusCode() >= 500 ? 502 : 400);
                    // Si el problema es la version de la API, se prueba la siguiente; si no, se corta.
                    if (msg.toLowerCase().contains("version")) continue;
                    throw ultimo;
                }
                return nodo;
            } catch (IOException e) {
                throw new PasarelaException("No fue posible comunicarse con Stripe: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new PasarelaException("La comunicación con Stripe fue interrumpida.");
            }
        }
        throw ultimo != null ? ultimo : new PasarelaException("No se pudo usar la API v2 de Stripe.");
    }

    @Override public String nombre() { return "stripe"; }

    @Override public boolean configurada() { return claveSecreta != null && !claveSecreta.isBlank(); }

    @Override public boolean modoPrueba() { return configurada() && (claveSecreta.startsWith("sk_test_") || claveSecreta.startsWith("rk_test_")); }

    private void exigirListo() {
        if (!configurada()) throw new PasarelaException("La pasarela de pagos no está configurada. Define la variable de entorno STRIPE_SECRET_KEY (clave de prueba sk_test_...).", 503);
        if (!modoPrueba() && !permitirProduccion)
            throw new PasarelaException("Por seguridad solo se aceptan claves de PRUEBA (sk_test_...). No se mueve dinero real.", 503);
    }

    // ------------------------------------------------------------------ HTTP
    private static String codificar(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private JsonNode llamar(String metodo, String ruta, Map<String, String> params, String idempotencia) {
        exigirListo();
        try {
            StringBuilder cuerpo = new StringBuilder();
            if (params != null) {
                for (Map.Entry<String, String> e : params.entrySet()) {
                    if (cuerpo.length() > 0) cuerpo.append('&');
                    cuerpo.append(codificar(e.getKey())).append('=').append(codificar(e.getValue()));
                }
            }
            HttpRequest.Builder b = HttpRequest.newBuilder().timeout(Duration.ofSeconds(25))
                    .header("Authorization", "Bearer " + claveSecreta)
                    .header("Stripe-Version", "2024-06-20");
            if ("POST".equals(metodo)) {
                b.uri(URI.create(apiBase + ruta))
                 .header("Content-Type", "application/x-www-form-urlencoded")
                 .POST(HttpRequest.BodyPublishers.ofString(cuerpo.toString()));
                if (idempotencia != null) b.header("Idempotency-Key", idempotencia);
            } else {
                b.uri(URI.create(apiBase + ruta + (cuerpo.length() > 0 ? "?" + cuerpo : ""))).GET();
            }
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode nodo = json.readTree(r.body());
            if (r.statusCode() / 100 != 2) {
                String msg = nodo.path("error").path("message").asText("Error de la pasarela de pagos.");
                throw new PasarelaException("Stripe: " + msg, r.statusCode() >= 500 ? 502 : 400);
            }
            return nodo;
        } catch (IOException e) {
            throw new PasarelaException("No fue posible comunicarse con Stripe: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PasarelaException("La comunicación con Stripe fue interrumpida.");
        }
    }

    private static CuentaConectada cuenta(JsonNode n) {
        if (n.has("configuration") || n.has("dashboard")) { // Accounts v2
            boolean tarjetas = "active".equals(n.path("configuration").path("merchant").path("capabilities")
                    .path("card_payments").path("status").asText(""));
            boolean transferencias = "active".equals(n.path("configuration").path("recipient").path("capabilities")
                    .path("stripe_balance").path("stripe_transfers").path("status").asText(""));
            return new CuentaConectada(n.path("id").asText(), tarjetas || transferencias, transferencias,
                    tarjetas || transferencias || n.path("requirements").path("entries").isEmpty());
        }
        return new CuentaConectada(n.path("id").asText(), n.path("charges_enabled").asBoolean(false),
                n.path("payouts_enabled").asBoolean(false), n.path("details_submitted").asBoolean(false));
    }

    // ------------------------------------------------------------------ cuentas Express
    @Override
    public CuentaConectada crearCuentaProveedor(int idUsuario, String correo) {
        // 1) Accounts v2 (obligatorio para plataformas nuevas de Stripe).
        try {
            com.fasterxml.jackson.databind.node.ObjectNode c = json.createObjectNode();
            if (correo != null && !correo.isBlank()) c.put("contact_email", correo);
            c.putObject("identity").put("country", paisCuentas);
            c.put("dashboard", "express");
            com.fasterxml.jackson.databind.node.ObjectNode resp = c.putObject("defaults").putObject("responsibilities");
            resp.put("fees_collector", "application");
            resp.put("losses_collector", "stripe");
            com.fasterxml.jackson.databind.node.ObjectNode conf = c.putObject("configuration");
            conf.putObject("merchant").putObject("capabilities").putObject("card_payments").put("requested", true);
            conf.putObject("recipient").putObject("capabilities").putObject("stripe_balance")
                    .putObject("stripe_transfers").put("requested", true);
            c.putObject("metadata").put("id_usuario", String.valueOf(idUsuario));
            return cuenta(llamarV2("POST", "/v2/core/accounts", json.writeValueAsString(c), "eventrix-cuenta-v2-" + idUsuario));
        } catch (PasarelaException | com.fasterxml.jackson.core.JsonProcessingException e) {
            if (e instanceof PasarelaException pe && pe.getMessage() != null && pe.getMessage().contains("No fue posible")) throw pe;
            // 2) si v2 no esta disponible, se prueban los modelos anteriores (v1).
        }
        // Modelo "controller" / type=express (plataformas con Accounts v1).
        String[][] variantes = {
                // Panel Express, EVENTRIX paga las comisiones de Stripe, Stripe asume las perdidas por pagos.
                {"controller[stripe_dashboard][type]=express", "controller[fees][payer]=application",
                        "controller[losses][payments]=stripe", "controller[requirement_collection]=stripe"},
                // Igual, pero las comisiones de Stripe las asume la cuenta del proveedor.
                {"controller[stripe_dashboard][type]=express", "controller[fees][payer]=account",
                        "controller[losses][payments]=stripe", "controller[requirement_collection]=stripe"},
                // Plataformas antiguas.
                {"type=express"}
        };
        PasarelaException primero = null;
        for (int i = 0; i < variantes.length; i++) {
            Map<String, String> p = new LinkedHashMap<>();
            for (String par : variantes[i]) {
                int k = par.indexOf('=');
                p.put(par.substring(0, k), par.substring(k + 1));
            }
            p.put("country", paisCuentas);
            if (correo != null && !correo.isBlank()) p.put("email", correo);
            p.put("capabilities[card_payments][requested]", "true");
            p.put("capabilities[transfers][requested]", "true");
            p.put("metadata[id_usuario]", String.valueOf(idUsuario));
            try {
                return cuenta(llamar("POST", "/v1/accounts", p, "eventrix-cuenta-v" + (i + 2) + "-" + idUsuario));
            } catch (PasarelaException e) {
                if (primero == null) primero = e;
                if (e.getMessage() != null && e.getMessage().contains("No fue posible")) throw e; // fallo de red
            }
        }
        throw primero;
    }

    @Override
    public String enlaceVinculacion(String idCuenta) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode c = json.createObjectNode();
            c.put("account", idCuenta);
            com.fasterxml.jackson.databind.node.ObjectNode uso = c.putObject("use_case");
            uso.put("type", "account_onboarding");
            com.fasterxml.jackson.databind.node.ObjectNode ob = uso.putObject("account_onboarding");
            ob.putArray("configurations").add("merchant").add("recipient");
            ob.put("refresh_url", appUrl + "/?stripe=reintentar");
            ob.put("return_url", appUrl + "/?stripe=listo");
            String url = llamarV2("POST", "/v2/core/account_links", json.writeValueAsString(c), null).path("url").asText("");
            if (!url.isBlank()) return url;
        } catch (PasarelaException | com.fasterxml.jackson.core.JsonProcessingException e) {
            if (e instanceof PasarelaException pe && pe.getMessage() != null && pe.getMessage().contains("No fue posible")) throw pe;
            // si la cuenta es v1, se usa el enlace clasico
        }
        Map<String, String> p = new LinkedHashMap<>();
        p.put("account", idCuenta);
        p.put("type", "account_onboarding");
        p.put("refresh_url", appUrl + "/?stripe=reintentar");
        p.put("return_url", appUrl + "/?stripe=listo");
        return llamar("POST", "/v1/account_links", p, null).path("url").asText();
    }

    @Override
    public CuentaConectada consultarCuenta(String idCuenta) {
        try {
            return cuenta(llamarV2("GET", "/v2/core/accounts/" + codificar(idCuenta)
                    + "?include[]=configuration.merchant&include[]=configuration.recipient&include[]=requirements", null, null));
        } catch (PasarelaException e) {
            if (e.getMessage() != null && e.getMessage().contains("No fue posible")) throw e;
            // cuenta v1: consulta clasica
        }
        return cuenta(llamar("GET", "/v1/accounts/" + codificar(idCuenta), null, null));
    }

    // ------------------------------------------------------------------ pagos
    @Override
    public SesionPago crearSesionPago(SolicitudPago s) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("mode", "payment");
        // TARJETA = tarjeta de credito/debito; TRANSFERENCIA = debito bancario ACH (cuentas de EE. UU., solo USD).
        boolean ach = "TRANSFERENCIA".equals(s.medio());
        if (ach && !"usd".equalsIgnoreCase(s.moneda()))
            throw new PasarelaException("La transferencia bancaria (ACH) solo está disponible en dólares (USD).", 400);
        p.put("payment_method_types[0]", ach ? "us_bank_account" : "card");
        p.put("success_url", appUrl + "/?pago=ok&reserva=" + s.idSolicitud());
        p.put("cancel_url", appUrl + "/?pago=cancelado&reserva=" + s.idSolicitud());
        if (s.correoCliente() != null && !s.correoCliente().isBlank()) p.put("customer_email", s.correoCliente());
        p.put("line_items[0][quantity]", "1");
        p.put("line_items[0][price_data][currency]", s.moneda());
        p.put("line_items[0][price_data][unit_amount]", String.valueOf(s.montoMenorUnidad()));
        p.put("line_items[0][price_data][product_data][name]", s.descripcion());
        // La comision de EVENTRIX (configurable, 10 % por defecto) se retiene automaticamente; el resto va a la cuenta del proveedor.
        if (s.comisionMenorUnidad() > 0) p.put("payment_intent_data[application_fee_amount]", String.valueOf(s.comisionMenorUnidad()));
        p.put("payment_intent_data[transfer_data][destination]", s.cuentaProveedor());
        p.put("payment_intent_data[metadata][id_pago]", String.valueOf(s.idPago()));
        p.put("metadata[id_pago]", String.valueOf(s.idPago()));
        p.put("metadata[id_solicitud]", String.valueOf(s.idSolicitud()));
        p.put("expires_at", String.valueOf(Instant.now().plusSeconds(Math.max(30, s.minutosVigencia()) * 60L).getEpochSecond()));
        // Misma clave de idempotencia por pago: un reintento nunca crea un segundo cobro.
        return sesion(llamar("POST", "/v1/checkout/sessions", p, "eventrix-pago-" + s.idPago()));
    }

    // ------------------------------------------------------------------ pago grupal (cobro y transferencias separados)
    @Override
    public SesionPago crearSesionGrupo(SolicitudGrupo g) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("mode", "payment");
        boolean ach = "TRANSFERENCIA".equals(g.medio());
        if (ach && !"usd".equalsIgnoreCase(g.moneda()))
            throw new PasarelaException("La transferencia bancaria (ACH) solo está disponible en dólares (USD).", 400);
        p.put("payment_method_types[0]", ach ? "us_bank_account" : "card");
        p.put("success_url", appUrl + "/?pago=ok&grupo=" + g.idGrupo());
        p.put("cancel_url", appUrl + "/?pago=cancelado&grupo=" + g.idGrupo());
        if (g.correoCliente() != null && !g.correoCliente().isBlank()) p.put("customer_email", g.correoCliente());
        int i = 0;
        for (LineaGrupo l : g.lineas()) {
            p.put("line_items[" + i + "][quantity]", "1");
            p.put("line_items[" + i + "][price_data][currency]", g.moneda());
            p.put("line_items[" + i + "][price_data][unit_amount]", String.valueOf(l.montoMenorUnidad()));
            p.put("line_items[" + i + "][price_data][product_data][name]", l.descripcion());
            i++;
        }
        // Todo el dinero entra a la cuenta de EVENTRIX; despues se transfiere a cada proveedor con el mismo transfer_group.
        p.put("payment_intent_data[transfer_group]", "EVX-G" + g.idGrupo());
        p.put("payment_intent_data[metadata][id_grupo]", String.valueOf(g.idGrupo()));
        p.put("metadata[id_grupo]", String.valueOf(g.idGrupo()));
        p.put("expires_at", String.valueOf(Instant.now().plusSeconds(Math.max(30, g.minutosVigencia()) * 60L).getEpochSecond()));
        return sesion(llamar("POST", "/v1/checkout/sessions", p, "eventrix-grupo-" + g.idGrupo()));
    }

    @Override
    public String cargoDePago(String idPagoPasarela) {
        JsonNode n = llamar("GET", "/v1/payment_intents/" + codificar(idPagoPasarela), null, null);
        String cargo = n.path("latest_charge").isNull() ? "" : n.path("latest_charge").asText("");
        if (cargo.isBlank()) throw new PasarelaException("El cobro todavía no tiene un cargo asociado.", 409);
        return cargo;
    }

    @Override
    public String transferir(TransferenciaProveedor t) {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("amount", String.valueOf(t.montoMenorUnidad()));
        p.put("currency", t.moneda());
        p.put("destination", t.cuentaProveedor());
        p.put("transfer_group", t.grupo());
        if (t.cargo() != null && !t.cargo().isBlank()) p.put("source_transaction", t.cargo());
        p.put("metadata[id_pago]", String.valueOf(t.idPago()));
        p.put("description", "EVENTRIX · pago #" + t.idPago());
        // La misma clave de idempotencia por pago: un reintento nunca duplica la transferencia.
        return llamar("POST", "/v1/transfers", p, "eventrix-transfer-" + t.idPago()).path("id").asText();
    }

    @Override
    public SesionPago consultarSesion(String idSesion) {
        return sesion(llamar("GET", "/v1/checkout/sessions/" + codificar(idSesion), null, null));
    }

    private static SesionPago sesion(JsonNode n) {
        String idPago = n.path("metadata").path("id_pago").asText("");
        return new SesionPago(n.path("id").asText(), n.path("url").isNull() ? null : n.path("url").asText(null),
                n.path("payment_status").asText(""), n.path("status").asText(""),
                n.has("amount_total") && !n.get("amount_total").isNull() ? n.get("amount_total").asLong() : null,
                n.path("payment_intent").isNull() ? null : n.path("payment_intent").asText(null),
                idPago.matches("\\d+") ? Integer.valueOf(idPago) : null);
    }

    // ------------------------------------------------------------------ webhook
    @Override
    public EventoPasarela leerEvento(String cuerpo, String firma) {
        if (secretoWebhook == null || secretoWebhook.isBlank())
            throw new PasarelaException("Falta la variable de entorno STRIPE_WEBHOOK_SECRET.", 503);
        if (cuerpo == null || firma == null || firma.isBlank()) throw new PasarelaException("Firma ausente.", 400);
        String marca = null;
        java.util.List<String> firmas = new java.util.ArrayList<>();
        for (String parte : firma.split(",")) {
            String[] kv = parte.trim().split("=", 2);
            if (kv.length != 2) continue;
            if (kv[0].equals("t")) marca = kv[1];
            else if (kv[0].equals("v1")) firmas.add(kv[1]);
        }
        if (marca == null || firmas.isEmpty() || !marca.matches("\\d{1,12}")) throw new PasarelaException("Firma inválida.", 400);
        if (Math.abs(Instant.now().getEpochSecond() - Long.parseLong(marca)) > toleranciaSegundos)
            throw new PasarelaException("La firma del webhook expiró.", 400);
        String esperada = hmac(marca + "." + cuerpo);
        boolean ok = false;
        for (String f : firmas) {
            ok |= MessageDigest.isEqual(esperada.getBytes(StandardCharsets.UTF_8), f.getBytes(StandardCharsets.UTF_8));
        }
        if (!ok) throw new PasarelaException("Firma inválida.", 400);
        try {
            JsonNode n = json.readTree(cuerpo);
            return new EventoPasarela(n.path("id").asText(), n.path("type").asText(), n.path("data").path("object"));
        } catch (IOException e) {
            throw new PasarelaException("Evento ilegible.", 400);
        }
    }

    private String hmac(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretoWebhook.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new PasarelaException("No fue posible validar la firma.", 500);
        }
    }
}

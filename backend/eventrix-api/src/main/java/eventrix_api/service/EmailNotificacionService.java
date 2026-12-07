package eventrix_api.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
public class EmailNotificacionService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String remitente;

    @Value("${eventrix.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    public EmailNotificacionService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void enviarAprobacion(String correo, String nombre, String token) {
        String enlace = frontendUrl.replaceAll("/+$", "")
                + "/activar-proveedor?token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);

        String asunto = "EVENTRIX - Tu solicitud de proveedor fue aprobada";

        String nombreSeguro = escaparHtml(nombre);
        String enlaceSeguro = escaparHtml(enlace);

        String textoPlano = """
                Hola %s,

                ¡Buenas noticias! Tu solicitud para registrarte como proveedor en EVENTRIX ha sido aprobada.

                Para activar tu cuenta, ingresa al siguiente enlace:

                %s

                Este enlace es válido durante 48 horas.

                Si no solicitaste este registro, puedes ignorar este mensaje.

                Equipo EVENTRIX
                """.formatted(nombre, enlace);

        String contenidoHtml = """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Solicitud aprobada - EVENTRIX</title>
                </head>
                <body style="margin:0;padding:0;background-color:#FAF5FD;font-family:Arial,Helvetica,sans-serif;color:#29213f;">
                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="background-color:#FAF5FD;padding:35px 12px;">
                        <tr>
                            <td align="center">
                                <table role="presentation" width="600" cellspacing="0" cellpadding="0" border="0" style="width:100%%;max-width:600px;background:#FFFFFF;border-radius:18px;overflow:hidden;">
                                    <tr>
                                        <td align="center" style="background:#1A052D;padding:34px 20px;">
                                            <div style="font-size:31px;font-weight:bold;letter-spacing:2px;color:#FFFFFF;">EVENTRIX</div>
                                            <div style="font-size:12px;color:#D9B9F0;margin-top:8px;letter-spacing:2px;">CONECTAMOS EXPERIENCIAS</div>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:38px 34px 20px;">
                                            <div style="display:inline-block;background:#E8F7EF;color:#267B42;padding:9px 15px;border-radius:20px;font-size:12px;font-weight:bold;">
                                                SOLICITUD APROBADA
                                            </div>
                                            <h1 style="color:#2B073D;font-size:27px;line-height:1.3;margin:22px 0 14px;">
                                                ¡Ya eres parte de EVENTRIX!
                                            </h1>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 16px;">
                                                Hola <strong style="color:#2B073D;">%s</strong>,
                                            </p>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 20px;">
                                                Tenemos excelentes noticias. Tu solicitud para registrarte como proveedor ha sido <strong style="color:#267B42;">aprobada</strong>.
                                            </p>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 26px;">
                                                Solo falta un paso: crea tu contraseña y activa tu cuenta para comenzar a formar parte de nuestra comunidad.
                                            </p>
                                            <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0">
                                                <tr>
                                                    <td align="center" style="padding:8px 0 25px;">
                                                        <a href="%s" style="display:inline-block;background:#7A3EF0;color:#FFFFFF;text-decoration:none;font-size:15px;font-weight:bold;padding:17px 32px;border-radius:10px;">
                                                            ACTIVAR MI CUENTA
                                                        </a>
                                                    </td>
                                                </tr>
                                            </table>
                                            <div style="background:#FAF5FD;border-left:4px solid #B14CDB;padding:16px 18px;border-radius:8px;margin-bottom:22px;">
                                                <p style="font-size:13px;line-height:1.7;color:#604F68;margin:0;">
                                                    <strong style="color:#3A0B58;">Importante:</strong> Este enlace de activación es válido durante <strong>48 horas</strong>. Después de ese tiempo tendrás que solicitar uno nuevo.
                                                </p>
                                            </div>
                                            <p style="font-size:12px;line-height:1.7;color:#887990;margin:0;">
                                                Si el botón no funciona, copia y pega este enlace en tu navegador:<br>
                                                <a href="%s" style="color:#7A3EF0;word-break:break-all;">%s</a>
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:20px 34px 32px;">
                                            <p style="font-size:14px;line-height:1.7;color:#604F68;margin:0;">
                                                ¡Gracias por confiar en EVENTRIX!
                                            </p>
                                            <p style="font-size:14px;font-weight:bold;color:#3A0B58;margin:12px 0 0;">
                                                Equipo EVENTRIX
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td align="center" style="background:#1A052D;padding:23px 18px;">
                                            <p style="font-size:12px;color:#D9B9F0;margin:0;">
                                                © EVENTRIX · Todos los derechos reservados
                                            </p>
                                            <p style="font-size:11px;color:#B99ACB;margin:9px 0 0;">
                                                Este es un mensaje automático. Por favor, no respondas a este correo.
                                            </p>
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(nombreSeguro, enlaceSeguro, enlaceSeguro, enlaceSeguro);

        enviar(correo, asunto, textoPlano, contenidoHtml);
    }

    public void enviarRecuperacion(String correo, String nombre, String token) {
        String enlace = frontendUrl.replaceAll("/+$", "")
                + "/restablecer-clave?token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);

        String asunto = "EVENTRIX - Restablece tu contraseña";
        String nombreSeguro = escaparHtml(nombre);
        String enlaceSeguro = escaparHtml(enlace);

        String textoPlano = """
                Hola %s,

                Recibimos una solicitud para restablecer tu contraseña de EVENTRIX.

                Ingresa al siguiente enlace para crear una nueva:

                %s

                Este enlace es válido durante 1 hora y solo puede usarse una vez.
                Si no fuiste tú, ignora este mensaje: tu contraseña no cambiará.

                Equipo EVENTRIX
                """.formatted(nombre, enlace);

        String contenidoHtml = """
                <!DOCTYPE html>
                <html lang="es"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
                <body style="margin:0;padding:0;background-color:#FAF5FD;font-family:Arial,Helvetica,sans-serif;color:#29213f;">
                <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="background-color:#FAF5FD;padding:35px 12px;"><tr><td align="center">
                <table role="presentation" width="600" cellspacing="0" cellpadding="0" border="0" style="width:100%%;max-width:600px;background:#FFFFFF;border-radius:18px;overflow:hidden;">
                  <tr><td align="center" style="background:#1A052D;padding:34px 20px;">
                    <div style="font-size:31px;font-weight:bold;letter-spacing:2px;color:#FFFFFF;">EVENTRIX</div>
                    <div style="font-size:12px;color:#D9B9F0;margin-top:8px;letter-spacing:2px;">GESTIÓN INTELIGENTE DE EVENTOS</div>
                  </td></tr>
                  <tr><td style="padding:38px 34px 20px;">
                    <div style="display:inline-block;background:#F3E6FB;color:#6B1F8F;padding:9px 15px;border-radius:20px;font-size:12px;font-weight:bold;">RECUPERAR CONTRASEÑA</div>
                    <h1 style="color:#2B073D;font-size:26px;line-height:1.3;margin:22px 0 14px;">Restablece tu contraseña</h1>
                    <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 16px;">Hola <strong style="color:#2B073D;">%s</strong>,</p>
                    <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 26px;">Recibimos una solicitud para restablecer tu contraseña. Toca el botón para crear una nueva.</p>
                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0"><tr><td align="center" style="padding:8px 0 25px;">
                      <a href="%s" style="display:inline-block;background:#7A3EF0;color:#FFFFFF;text-decoration:none;font-size:15px;font-weight:bold;padding:17px 32px;border-radius:10px;">RESTABLECER CONTRASEÑA</a>
                    </td></tr></table>
                    <div style="background:#FAF5FD;border-left:4px solid #B14CDB;padding:16px 18px;border-radius:8px;margin-bottom:22px;">
                      <p style="font-size:13px;line-height:1.7;color:#604F68;margin:0;"><strong style="color:#3A0B58;">Importante:</strong> el enlace es válido durante <strong>1 hora</strong> y solo puede usarse una vez. Si no fuiste tú, ignora este mensaje.</p>
                    </div>
                    <p style="font-size:12px;line-height:1.7;color:#887990;margin:0;">Si el botón no funciona, copia este enlace:<br><a href="%s" style="color:#7A3EF0;word-break:break-all;">%s</a></p>
                  </td></tr>
                  <tr><td align="center" style="background:#1A052D;padding:23px 18px;">
                    <p style="font-size:12px;color:#D9B9F0;margin:0;">© EVENTRIX · Todos los derechos reservados</p>
                  </td></tr>
                </table></td></tr></table></body></html>
                """.formatted(nombreSeguro, enlaceSeguro, enlaceSeguro, enlaceSeguro);

        enviar(correo, asunto, textoPlano, contenidoHtml);
    }

    public void enviarRechazo(String correo, String nombre, String motivo) {
        String asunto = "EVENTRIX - Actualización de tu solicitud de proveedor";

        String nombreSeguro = escaparHtml(nombre);
        String motivoSeguro = escaparHtml(motivo).replace("\n", "<br>");

        String textoPlano = """
                Hola %s,

                Te informamos que tu solicitud para registrarte como proveedor en EVENTRIX no fue aprobada.

                Motivo indicado por el administrador:

                %s

                Si deseas obtener más información, puedes comunicarte con el equipo de EVENTRIX.

                Equipo EVENTRIX
                """.formatted(nombre, motivo);

        String contenidoHtml = """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Actualización de solicitud - EVENTRIX</title>
                </head>
                <body style="margin:0;padding:0;background-color:#FAF5FD;font-family:Arial,Helvetica,sans-serif;color:#29213f;">
                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="background-color:#FAF5FD;padding:35px 12px;">
                        <tr>
                            <td align="center">
                                <table role="presentation" width="600" cellspacing="0" cellpadding="0" border="0" style="width:100%%;max-width:600px;background:#FFFFFF;border-radius:18px;overflow:hidden;">
                                    <tr>
                                        <td align="center" style="background:#1A052D;padding:34px 20px;">
                                            <div style="font-size:31px;font-weight:bold;letter-spacing:2px;color:#FFFFFF;">EVENTRIX</div>
                                            <div style="font-size:12px;color:#D9B9F0;margin-top:8px;letter-spacing:2px;">CONECTAMOS EXPERIENCIAS</div>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:38px 34px 20px;">
                                            <div style="display:inline-block;background:#FFF1F1;color:#B42335;padding:9px 15px;border-radius:20px;font-size:12px;font-weight:bold;">
                                                ACTUALIZACIÓN DE SOLICITUD
                                            </div>
                                            <h1 style="color:#2B073D;font-size:26px;line-height:1.3;margin:22px 0 15px;">
                                                Tenemos una actualización para ti
                                            </h1>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 16px;">
                                                Hola <strong style="color:#2B073D;">%s</strong>,
                                            </p>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 24px;">
                                                Gracias por tu interés en formar parte de EVENTRIX. Después de revisar tu solicitud, lamentamos informarte que en esta ocasión no ha sido aprobada.
                                            </p>
                                            <div style="background:#FFF7F7;border:1px solid #F3C9CE;border-radius:12px;padding:21px;margin-bottom:24px;">
                                                <p style="font-size:13px;font-weight:bold;color:#A32A2A;margin:0 0 12px;">
                                                    MOTIVO DE LA DECISIÓN
                                                </p>
                                                <p style="font-size:14px;line-height:1.8;color:#604F68;margin:0;word-break:break-word;">
                                                    %s
                                                </p>
                                            </div>
                                            <p style="font-size:14px;line-height:1.8;color:#604F68;margin:0 0 20px;">
                                                Si necesitas más información sobre esta decisión, puedes comunicarte con el equipo de EVENTRIX.
                                            </p>
                                            <div style="background:#FAF5FD;border-radius:10px;padding:17px;">
                                                <p style="font-size:13px;line-height:1.7;color:#604F68;margin:0;">
                                                    Agradecemos tu tiempo y el interés que has demostrado en nuestra plataforma. Te animamos a seguir adelante con tus proyectos.
                                                </p>
                                            </div>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:15px 34px 32px;">
                                            <p style="font-size:14px;color:#604F68;margin:0 0 8px;">
                                                Atentamente,
                                            </p>
                                            <p style="font-size:14px;font-weight:bold;color:#3A0B58;margin:0;">
                                                Equipo EVENTRIX
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td align="center" style="background:#1A052D;padding:23px 18px;">
                                            <p style="font-size:12px;color:#D9B9F0;margin:0;">
                                                © EVENTRIX · Todos los derechos reservados
                                            </p>
                                            <p style="font-size:11px;color:#B99ACB;margin:9px 0 0;">
                                                Este es un mensaje automático. Por favor, no respondas a este correo.
                                            </p>
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(nombreSeguro, motivoSeguro);

        enviar(correo, asunto, textoPlano, contenidoHtml);
    }

    public void enviarDocumentosFaltantes(String correo, String nombre, String token,
                                          java.util.List<String> documentos) {
        String enlace = frontendUrl.replaceAll("/+$", "")
                + "/completar-documentos?token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);

        String asunto = "EVENTRIX - Faltan documentos en tu solicitud de proveedor";

        String nombreSeguro = escaparHtml(nombre);
        String enlaceSeguro = escaparHtml(enlace);

        StringBuilder listaTexto = new StringBuilder();
        StringBuilder listaHtml = new StringBuilder();
        for (String documento : documentos) {
            listaTexto.append("- ").append(documento).append("\n");
            listaHtml.append("<li style=\"margin:0 0 8px;\">")
                    .append(escaparHtml(documento)).append("</li>");
        }

        String textoPlano = """
                Hola %s,

                Revisamos tu solicitud para ser proveedor en EVENTRIX y todavía nos faltan estos documentos:

                %s
                Súbelos desde este enlace (válido por 7 días):

                %s

                Equipo EVENTRIX
                """.formatted(nombre, listaTexto, enlace);

        String contenidoHtml = """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Documentos pendientes - EVENTRIX</title>
                </head>
                <body style="margin:0;padding:0;background-color:#FAF5FD;font-family:Arial,Helvetica,sans-serif;color:#29213f;">
                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="background-color:#FAF5FD;padding:35px 12px;">
                        <tr>
                            <td align="center">
                                <table role="presentation" width="600" cellspacing="0" cellpadding="0" border="0" style="width:100%%;max-width:600px;background:#FFFFFF;border-radius:18px;overflow:hidden;">
                                    <tr>
                                        <td align="center" style="background:#1A052D;padding:34px 20px;">
                                            <div style="font-size:31px;font-weight:bold;letter-spacing:2px;color:#FFFFFF;">EVENTRIX</div>
                                            <div style="font-size:12px;color:#D9B9F0;margin-top:8px;letter-spacing:2px;">CONECTAMOS EXPERIENCIAS</div>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:38px 34px 20px;">
                                            <div style="display:inline-block;background:#FFF6E0;color:#9A6A00;padding:9px 15px;border-radius:20px;font-size:12px;font-weight:bold;">
                                                DOCUMENTOS PENDIENTES
                                            </div>
                                            <h1 style="color:#2B073D;font-size:26px;line-height:1.3;margin:22px 0 15px;">
                                                Necesitamos que completes tu solicitud
                                            </h1>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 16px;">
                                                Hola <strong style="color:#2B073D;">%s</strong>,
                                            </p>
                                            <p style="font-size:15px;line-height:1.8;color:#604F68;margin:0 0 18px;">
                                                Revisamos tu solicitud para ser proveedor y todavía nos faltan estos documentos:
                                            </p>
                                            <ul style="font-size:15px;line-height:1.6;color:#2B073D;margin:0 0 26px;padding-left:20px;">%s</ul>
                                            <div style="text-align:center;margin:0 0 24px;">
                                                <a href="%s" style="display:inline-block;background:#7B1FA2;color:#FFFFFF;text-decoration:none;font-weight:bold;font-size:15px;padding:14px 30px;border-radius:12px;">
                                                    Subir mis documentos
                                                </a>
                                            </div>
                                            <p style="font-size:13px;line-height:1.7;color:#604F68;margin:0;">
                                                El enlace es válido durante 7 días. Si el botón no funciona, copia esta dirección en tu navegador:<br>
                                                <span style="word-break:break-all;color:#7B1FA2;">%s</span>
                                            </p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td style="padding:15px 34px 32px;">
                                            <p style="font-size:14px;color:#604F68;margin:0 0 8px;">Atentamente,</p>
                                            <p style="font-size:14px;font-weight:bold;color:#3A0B58;margin:0;">Equipo EVENTRIX</p>
                                        </td>
                                    </tr>
                                    <tr>
                                        <td align="center" style="background:#1A052D;padding:23px 18px;">
                                            <p style="font-size:12px;color:#D9B9F0;margin:0;">© EVENTRIX · Todos los derechos reservados</p>
                                            <p style="font-size:11px;color:#B99ACB;margin:9px 0 0;">Este es un mensaje automático. Por favor, no respondas a este correo.</p>
                                        </td>
                                    </tr>
                                </table>
                            </td>
                        </tr>
                    </table>
                </body>
                </html>
                """.formatted(nombreSeguro, listaHtml, enlaceSeguro, enlaceSeguro);

        enviar(correo, asunto, textoPlano, contenidoHtml);
    }

    private String escaparHtml(String valor) {
        if (valor == null) {
            return "";
        }

        return valor.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    /** Envío genérico (facturas y comprobantes). */
    public void enviarCorreo(String destinatario, String asunto,
                             String textoPlano, String contenidoHtml) {
        enviar(destinatario, asunto, textoPlano, contenidoHtml);
    }


    private static final java.net.http.HttpClient BREVO_HTTP =
        java.net.http.HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(15))
            .build();

    private static String json(String valor) {
        if (valor == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 32) {
                        b.append(String.format("\\u%04x", (int)c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.append("\"").toString();
    }

    private void enviar(String destinatario, String asunto,
                        String textoPlano, String contenidoHtml) {

        String apiKey = System.getenv("BREVO_API_KEY");
        String email = System.getenv("BREVO_SENDER_EMAIL");
        String nombre = System.getenv("BREVO_SENDER_NAME");

        if (apiKey == null || apiKey.isBlank()
                || email == null || email.isBlank()) {
            System.err.println("EVENTRIX: Brevo no configurado.");
            return;
        }

        if (nombre == null || nombre.isBlank()) {
            nombre = "EVENTRIX";
        }

        try {
            String cuerpo = "{"
                + "\"sender\":{\"name\":" + json(nombre)
                + ",\"email\":" + json(email) + "},"
                + "\"to\":[{\"email\":" + json(destinatario) + "}],"
                + "\"subject\":" + json(asunto) + ","
                + "\"replyTo\":{\"email\":" + json(email) + "},"
                + (contenidoHtml != null && !contenidoHtml.isBlank()
                    ? "\"htmlContent\":" + json(contenidoHtml)
                    : "\"textContent\":" + json(textoPlano))
                + "}";

            var solicitud = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(
                    "https://api.brevo.com/v3/smtp/email"))
                .timeout(java.time.Duration.ofSeconds(25))
                .header("api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers
                    .ofString(cuerpo, StandardCharsets.UTF_8))
                .build();

            var respuesta = BREVO_HTTP.send(
                solicitud,
                java.net.http.HttpResponse.BodyHandlers.ofString()
            );

            if (respuesta.statusCode() >= 200
                    && respuesta.statusCode() < 300) {
                System.out.println(
                    "EVENTRIX: correo aceptado por Brevo.");
            } else {
                System.err.println(
                    "EVENTRIX: error Brevo HTTP "
                    + respuesta.statusCode());
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("EVENTRIX: envio interrumpido.");
        } catch (Exception e) {
            System.err.println("EVENTRIX: error de correo "
                + e.getClass().getSimpleName());
        }
    }
}

package eventrix_api.controller;

import eventrix_api.service.PagosService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Webhook de la pasarela. Es publico (no lleva JWT) pero NO confia en nadie:
 * cada llamada se valida con la firma HMAC del secreto STRIPE_WEBHOOK_SECRET.
 */
@RestController
@RequestMapping("/api/stripe")
public class StripeWebhookController {

    private final PagosService service;

    public StripeWebhookController(PagosService service) { this.service = service; }

    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> recibir(@RequestBody String cuerpo,
                                                       @RequestHeader(value = "Stripe-Signature", required = false) String firma) {
        return ResponseEntity.ok(service.procesarEvento(cuerpo, firma));
    }
}

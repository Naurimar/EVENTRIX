# EVENTRIX · Pruebas manuales (Plan de Calidad ADSO-QA-01)

Marca cada fila con APROBADA o FALLIDA y una nota corta. Navegador: Chrome. Backend y frontend corriendo.

| ID | Qué hacer | Resultado esperado | Resultado (APROBADA / FALLIDA) | Nota |
|----|-----------|--------------------|-------------------------------|------|
| UX-01 | Registrar un cliente con una clave de 6 caracteres | Mensaje rojo debajo del campo, sin ventana emergente | | |
| UX-02 | Registrar un cliente sin marcar la política de privacidad | No deja continuar y avisa debajo de la casilla | | |
| UX-03 | Crear un evento y elegir el tipo | Solo aparecen Boda, Cumpleaños y Quinceañeros | | |
| UX-04 | Crear un evento con una fecha de ayer | El campo no permite fechas pasadas | | |
| UX-05 | Como proveedor, crear un servicio de la categoría "Lugares" con dirección "asdf" | Rechaza la dirección y muestra aviso | | |
| UX-06 | Guardar un servicio correctamente | Aviso verde que se cierra solo (sin botón Aceptar) | | |
| UX-07 | Como cliente, solicitar un servicio y pagar el anticipo (tarjeta de prueba 4242 4242 4242 4242) | Se confirma el pago del 50 % y se habilita el chat | | |
| UX-08 | Como proveedor, ver el valor de la comisión | Se muestra 10 % y el neto del 90 % solo al proveedor | | |
| UX-09 | Como cliente, ver el pago | NO aparece la comisión | | |
| UX-10 | Cancelar una reserva con una razón | El cuadro de cancelación se ve ordenado y cuenta los caracteres | | |
| UX-11 | Como administrador, desactivar una cuenta con motivo | La persona no puede entrar y ve el mensaje de cuenta desactivada | | |
| UX-12 | Entrar con Google con un correo ya registrado | Inicia sesión en la misma cuenta | | |
| UX-13 | Abrir la tarjeta del evento pagado al 50 % | Muestra la foto del evento elegido (no una imagen genérica) | | |
| ACC-01 | Navegar el formulario de inicio de sesión solo con el teclado (Tab, Enter) | Todo se alcanza y el foco se ve | | |
| ACC-02 | Ampliar la página al 200 % | No se pierde contenido ni botones | | |
| RESP-01 | Ancho de ventana 375 px (móvil) | Sin desbordes horizontales en inicio de sesión, eventos y reservas | | |
| NAV-01 | Repetir el inicio de sesión y crear un evento en Edge | Funciona igual | | |
| NAV-02 | Repetir el inicio de sesión y crear un evento en Firefox | Funciona igual | | |

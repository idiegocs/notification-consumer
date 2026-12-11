# notification-processing Specification

## Purpose

Procesamiento de cada notificación válida como una saga: una secuencia ordenada de pasos (por ahora, registrar en log y enviar email) que se completa entera antes de confirmar el mensaje al broker y que deja rastro de cada paso en el log.

## Requirements

### Requirement: Pasos en orden
El sistema SHALL procesar cada notificación válida ejecutando sus pasos uno detrás de otro, en un orden fijo: primero el registro en log y después el envío de email. Un paso MUST empezar solo cuando el anterior haya terminado bien.

#### Scenario: Orden de los pasos
- **WHEN** llega la notificación `{"id":"a1","description":"Alta","detail":{"petId":7}}` con el email activado
- **THEN** el sistema registra la notificación en el log
- **AND** a continuación envía el email de la notificación `a1`

#### Scenario: Paso desactivado
- **WHEN** llega una notificación válida con el envío de email desactivado
- **THEN** el sistema ejecuta solo el registro en log y no intenta enviar ningún email

### Requirement: Confirmación al completar todos los pasos
El sistema SHALL confirmar el mensaje al broker (ACK) solo cuando todos los pasos de su procesamiento hayan terminado bien.

#### Scenario: Todos los pasos correctos
- **WHEN** el registro en log y el envío de email de la notificación `a1` terminan bien
- **THEN** el sistema confirma el mensaje `a1` al broker
- **AND** el mensaje deja de estar en la cola

#### Scenario: ACK pendiente mientras se envía el email
- **WHEN** la notificación `a1` ya está registrada en el log pero su email todavía se está enviando
- **THEN** el mensaje `a1` sigue sin confirmar en el broker

### Requirement: Fallo de un paso
Si un paso falla, el sistema MUST NOT ejecutar los pasos siguientes ni confirmar el mensaje. Lo SHALL devolver a la cola una vez y, si vuelve a fallar en su reentrega, SHALL descartarlo sin reencolarlo. En ambos casos MUST seguir procesando los mensajes siguientes.

#### Scenario: Falla el envío de email
- **WHEN** el registro en log de la notificación `a1` termina bien pero su email no se puede enviar
- **THEN** el mensaje `a1` vuelve a la cola sin confirmarse
- **AND** el log contiene una entrada de error que identifica el paso que ha fallado y el mensaje `a1`

#### Scenario: Vuelve a fallar en la reentrega
- **WHEN** el mensaje `a1` se reentrega después de un fallo y su procesamiento vuelve a fallar
- **THEN** el mensaje `a1` se descarta sin volver a la cola
- **AND** el mensaje siguiente de la cola se procesa con normalidad

### Requirement: Trazabilidad de cada paso
Por cada paso ejecutado, el sistema SHALL escribir en el log el nombre del paso, el id de la notificación, el resultado (correcto o error) y su duración, con el request id del mensaje.

#### Scenario: Pasos registrados
- **WHEN** la notificación `a1` se procesa con éxito con el email activado
- **THEN** el log contiene una entrada por el paso de registro y otra por el paso de email, cada una con su resultado y duración
- **AND** todas esas entradas llevan el request id del mensaje `a1`

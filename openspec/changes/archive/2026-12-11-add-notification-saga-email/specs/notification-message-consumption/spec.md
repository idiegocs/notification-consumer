## MODIFIED Requirements

### Requirement: Registro del mensaje en el log
Por cada mensaje válido recibido, el sistema SHALL escribir una entrada de log de nivel INFO que incluya su `id`, su `description` y su `detail` como JSON. Este registro es el primer paso del procesamiento de la notificación.

#### Scenario: Mensaje registrado
- **WHEN** se recibe el mensaje `{"id":"a1","description":"Alta","detail":{"petId":7}}`
- **THEN** el log contiene una entrada INFO con `a1`, `Alta` y `{"petId":7}`

#### Scenario: Confirmación manual registrada
- **WHEN** el mensaje `a1` se ha registrado en el log y el resto de pasos de su procesamiento han terminado bien
- **THEN** el sistema confirma el mensaje al broker (ACK manual) solo después de completar todos los pasos
- **AND** el log contiene, a continuación, una entrada INFO que indica que el ACK del mensaje `a1` se envió correctamente

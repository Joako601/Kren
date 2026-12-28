# Funciones

Qué hace cada parte de Kren hoy, incluido lo que todavía no se publica en una versión (ver
[CHANGELOG](../CHANGELOG.md)). Las palabras del dominio, como corte, MSI o disponible real, están en el
[glosario](glosario.md).

## Tu dinero

| Área | Qué hace |
|---|---|
| **Disponible real** | El saldo más bajo que tendrás en los próximos 30 días, después de pagos fijos, tarjetas y metas. Incluye una línea de tiempo día por día (D-017). |
| **Movimientos** | Gastos, ingresos y transferencias entre cuentas propias, en partida doble. Inicio enseña los últimos días; el historial va por mes, con lo que entró y salió, y se busca por nota, categoría, persona o monto y se filtra por tipo, categoría y cuenta (D-041). No deja gastar más de lo que hay en la cuenta o en la línea de la tarjeta. |
| **Pagos y cobros fijos** | De cada semana a cada año. Se registran con un toque y avisan un día antes (D-016). Su pantalla dice cuánto te queda al mes, qué cae cada día y cuál es tu mes más pesado; al agregar uno se ve cómo queda el Disponible real (D-040). |
| **Préstamos** | "Me deben / Debo", por persona: cuánto, desde cuándo y cada préstamo y pago. No cuentan como gasto ni ingreso, y sí en tu patrimonio (D-035, D-042). |
| **Análisis** | Flujo, gasto por categoría, curva de saldo y patrimonio neto, por hoy, quincena, mes o tres meses, comparados con el periodo anterior (D-031, D-035). |
| **Cuentas y categorías** | En Perfil: con qué cuentas pagas y qué categorías usas en 90 días, archivar varias de una vez y las palabras con las que el dictado elige cada una (D-044). Una cuenta o tarjeta archivada se puede reactivar o eliminar definitivamente (D-045). |
| **Metas y topes** | Topes de gasto por categoría, propuestos según tus últimos meses y con aviso desde el 80 %. Metas de ahorro con cuánto apartar por quincena y cuándo llegarías (D-024, D-043). |

## Tarjetas de crédito

| Área | Qué hace |
|---|---|
| **Agregar y editar** | La propia tarjeta es el formulario: se toca el dato que se quiere escribir. Débito y crédito comparten pantalla, y antes de crear se ve cómo queda el Disponible real (D-038). |
| **Ciclo** | Fechas de corte y de pago, captura del estado de cuenta (pago para no generar intereses y pago mínimo), saldo a favor y predicción del siguiente ciclo con su margen de error (D-013). |
| **Detalle** | Fecha límite, el ciclo en una línea que se arrastra para ver cuándo se paga una compra, la deuda en tres partes y los últimos cortes con lo pagado y si fue a tiempo (D-039). |
| **Pagar** | Una barra de $0 a toda la deuda, con marcas en el mínimo, sin intereses y todo. Muestra el interés estimado, lo que seguirás debiendo y cómo queda el Disponible real (D-039). |
| **Meses sin intereses** | Compras a 3, 6, 9, 12, 18 o 24 meses, con la mensualidad repartida en cada corte. En Inicio, cuánto pagas al mes entre todas y cuándo termina cada una (D-022). |
| **Devoluciones** | Se registran desde el detalle de la tarjeta y bajan su deuda (D-035). |
| **Recordatorios** | Antes del corte, para capturar el estado de cuenta y antes de la fecha límite, con el monto. En Perfil se ven los próximos, se apaga cada tipo y se eligen la hora y los días de anticipación; ahí también se pueden encender "Falta un respaldo" y "Registrar tu día" (D-037). Las alarmas se vuelven a programar al reiniciar el teléfono (D-015). |

## Registrar sin teclear

Las tres formas llenan la misma hoja, y nada se guarda sin confirmar.

| Forma | Qué hace |
|---|---|
| **Aviso del banco** | Sugiere el movimiento a partir de la notificación. El formato de Nu está verificado; otras apps se leen de forma genérica. Si parece un pago fijo, lo dice y avanza su fecha al confirmar (D-027, D-034). También se puede guardar o descartar desde una notificación de Kren (D-046). |
| **Dictado** | "Gasté 150 en comida" llena monto, tipo, categoría y cuenta. El audio se procesa en el teléfono. |
| **Foto del ticket** | Llena monto, fecha y comercio, y sugiere la categoría. Kren no guarda copia de la foto (D-029). |
| **Widgets y atajos** | Siete widgets: disponible real, lo que tienes, lo que sigue, para hoy (con registrar, dictar y foto), logo a escala, próxima tarjeta y meta. Al dejar presionado el ícono: registrar, dictar, foto del ticket y próximos 30 días. Los montos salen tapados si la app abre con bloqueo o con montos ocultos, salvo que se elija otra cosa en Privacidad (D-034, D-037, D-046). |

## Privacidad y respaldo

| Área | Qué hace |
|---|---|
| **Privacidad** | Modo discreto que oculta los montos, desbloqueo con huella o PIN, pantallas protegidas contra capturas, montos opcionales en el widget y en los avisos, y opción de borrar todos los datos (D-028, D-037). Qué sale del teléfono está en [privacidad.md](privacidad.md). |
| **Respaldo** | Archivo cifrado con tu contraseña (PBKDF2 y AES-GCM), restauración en una sola transacción y exportación a CSV por mes, año o todo (D-018). Dice qué falta por respaldar y comprueba un archivo sin cambiar tus datos (D-037). |

## Mercado

Necesita una cuenta, con correo o Google, y conexión con el backend.

| Área | Qué hace |
|---|---|
| **Datos públicos** | Tipos de cambio con alertas, CETES y días inhábiles bancarios (D-025). |
| **Catálogo** | Productos financieros, con búsqueda por texto o por voz. Las tarjetas se comparan con tu propio uso, que se calcula en el teléfono y no se envía. |
| **Asistente** | Responde preguntas sobre el catálogo. El texto de la pregunta va al backend, que consulta a Gemini. |

## Capturas

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-inicio.png"><img src="capturas/claro-inicio.png" alt="Inicio: disponible real, cuentas, tarjeta y pagos fijos" width="195"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-captura.png"><img src="capturas/claro-captura.png" alt="Hoja para registrar un gasto de 236 pesos" width="195"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-movimientos.png"><img src="capturas/claro-movimientos.png" alt="Movimientos del mes agrupados por día" width="195"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-tarjeta.png"><img src="capturas/claro-tarjeta.png" alt="Tarjeta Nu: ciclo, uso de la línea y compras a meses" width="195"></picture>
<br>
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-analisis.png"><img src="capturas/claro-analisis.png" alt="Análisis del mes: saldo de los días pasados y proyección de los próximos 30" width="195"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-metas.png"><img src="capturas/claro-metas.png" alt="Metas, topes: gastado en el mes y cuánto queda por categoría" width="195"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="capturas/oscuro-metas-ahorro.png"><img src="capturas/claro-metas-ahorro.png" alt="Metas, ahorro: avance de cada meta y aporte sugerido por quincena" width="195"></picture>
</p>

<p align="center"><sub>Datos inventados. Se muestran en claro u oscuro según el tema de GitHub.</sub></p>

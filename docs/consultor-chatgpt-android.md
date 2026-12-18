# Consultor Android: ChatGPT con una cuenta propia

Este borrador usa [el flujo OSS oficial](https://developers.openai.com/siwc/token-sharing-open-source/sign-in), que registra al cliente y devuelve al navegador a un listener de loopback del dispositivo. No usa una clave API del usuario, cookies de ChatGPT ni el servidor de Basadrito. No usa el otro flujo de [Android App Links](https://developers.openai.com/siwc/native-mobile), que requiere un cliente público registrado y una URL HTTPS verificada.

## Comportamiento

- La cuarta opción abre el navegador del sistema para autenticar y autorizar. Usa PKCE S256, state y nonce, y verifica la firma e identidad del token contra las claves públicas de OpenAI. La opción solo queda lista si se acepta el permiso de uso del plan y hay un modelo disponible. La cuenta y el plan deben ser elegibles.
- Para este borrador, el token de acceso queda en memoria mientras el Consultor está abierto. Si se cierra o expira, se solicita volver a conectar; no se implementa renovación automática. Se conserva únicamente la identidad de registro cifrada por perfil local para evitar registrar otro cliente al reconectar. «Desvincular ChatGPT» elimina el registro local; el acceso del cliente se puede administrar desde ChatGPT.
- Cada consulta externa exige confirmación. El proveedor recibe ese mensaje, no el historial de Basadrito ni los registros académicos recuperados por la app. No lee conversaciones previas de ChatGPT. Sin contexto externo de las rondas anteriores, una repregunta genérica debe explicitar su contexto.
- La app usa el catálogo del usuario y la [Responses API pública](https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference) con streaming y sin almacenamiento solicitado. Solo completa el mensaje al recibir el evento final de éxito. Ante un error no cambia a Gemini ni a otro mecanismo de cobro.

## Validación en teléfono antes de fusionar

1. En un Android compacto, iniciar Basadrito, ir al Consultor y comprobar que cuando el teclado está cerrado el campo queda encima de la barra original. Abrir el teclado, enviar con el botón o la acción del teclado y revisar que la entrada permanezca visible.
2. Entrar al historial, abrir un chat, confirmar la eliminación de otro chat y verificar que el agrupamiento se conserve al reabrir el Consultor. Comprobar el cierre con la X.
3. En una cuenta de prueba elegible, elegir ChatGPT. Autorizar en el navegador, volver a Basadrito y confirmar el estado. Enviar una pregunta de prueba que no contenga datos personales. Debe pedir confirmación y producir una respuesta dentro del Consultor.
4. Probar una denegación, cancelación o cuenta sin permiso: no debe haber inferencia. Cancelar una confirmación no debe generar una llamada; preguntar por notas debe seguir usando la vía local. Desvincular y confirmar que no se puede enviar sin conectar otra vez.
5. Capturar el chat real con teclado abierto y cerrado usando datos de prueba. No adjuntar un historial con información personal.

# Consultor en Android

Las consultas directas sobre notas, tareas y materiales se resuelven en el dispositivo. Al pedir ayuda para analizar o priorizar se puede elegir un proveedor externo. La confirmación muestra la pregunta y permite añadir por separado datos de Intranet, pendientes de Moodle, cursos, resultados y los últimos mensajes del hilo. Todas las casillas comienzan desactivadas. El proveedor recibe las instrucciones del Consultor y el contenido autorizado.

- [ChatGPT para aplicaciones de código abierto](https://developers.openai.com/siwc/token-sharing-open-source/sign-in) comprueba la identidad y los permisos del plan mediante OAuth con PKCE. La sesión se guarda cifrada por perfil con Android Keystore y se renueva al consultar. Desvincular elimina las credenciales locales. Gestiona los permisos remotos en ChatGPT.
- [OpenRouter](https://openrouter.ai/docs/use-cases/oauth-pkce) abre el navegador y devuelve una clave personal mediante PKCE. Se almacena cifrada por perfil. El modelo predeterminado es `openrouter/free`. Para un identificador sin sufijo `:free` se requiere autorización de pago por sesión. Elimina la clave local con Desvincular y revócala desde el panel de OpenRouter.
- Gemini admite una clave manual durante la sesión del Consultor. Ningún error provoca un cambio automático de proveedor.

## Validación en teléfono antes de fusionar

1. En un Android compacto, iniciar Basadrito, ir al Consultor y comprobar que cuando el teclado está cerrado el campo queda encima de la barra original. Abrir el teclado, enviar con el botón o la acción del teclado y revisar que la entrada permanezca visible.
2. Entrar al historial, abrir un chat, confirmar la eliminación de otro chat y verificar que el agrupamiento se conserve al reabrir el Consultor. Comprobar el cierre con la X.
3. En una cuenta de prueba elegible, elegir ChatGPT. Autorizar en el navegador, volver a Basadrito y confirmar el estado. Enviar una pregunta de prueba que no contenga datos personales. Debe pedir confirmación y producir una respuesta dentro del Consultor.
4. Probar una denegación, cancelación o cuenta sin permiso: no debe haber inferencia. Cancelar una confirmación no debe generar una llamada; preguntar por notas debe seguir usando la vía local. Desvincular y confirmar que no se puede enviar sin conectar otra vez.
5. Capturar el chat real con teclado abierto y cerrado usando datos de prueba. No adjuntar un historial con información personal.
6. Conectar OpenRouter, cancelar y repetir. Verificar que al reabrir se conserva la conexión pero se restablece el modelo gratuito. Desvincular y comprobar que el perfil de otro usuario no cambia.
7. Probar «prioriza mis tareas» y marcar únicamente pendientes. Verificar que los datos de notas, mensajes anteriores y asistencia quedan fuera del envío.

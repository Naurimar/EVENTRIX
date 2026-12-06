-- EVENTRIX: recuperación de contraseña por correo
ALTER TABLE usuario
  ADD COLUMN reset_token_hash VARCHAR(64) NULL,
  ADD COLUMN reset_token_expira DATETIME NULL,
  ADD INDEX idx_usuario_reset_token (reset_token_hash);

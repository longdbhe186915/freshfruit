CREATE TABLE IF NOT EXISTS shipment_returns (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
 shipment_id BIGINT UNSIGNED NOT NULL UNIQUE,
 received_by BIGINT UNSIGNED NOT NULL,
 received_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 note VARCHAR(500) NOT NULL,
 line_details JSON NOT NULL,
 stock_document_id BIGINT UNSIGNED NULL UNIQUE,
 CONSTRAINT fk_sr_shipment FOREIGN KEY (shipment_id) REFERENCES shipments(id),
 CONSTRAINT fk_sr_actor FOREIGN KEY (received_by) REFERENCES users(id),
 CONSTRAINT fk_sr_document FOREIGN KEY (stock_document_id) REFERENCES stock_documents(id),
 CONSTRAINT ck_sr_lines CHECK (JSON_TYPE(line_details) = 'ARRAY' AND JSON_LENGTH(line_details) > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS order_refunds (
 id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
 order_id BIGINT UNSIGNED NOT NULL UNIQUE,
 complaint_id BIGINT UNSIGNED NULL UNIQUE,
 amount DECIMAL(15,2) NOT NULL,
 reason VARCHAR(500) NOT NULL,
 status_code VARCHAR(20) NOT NULL DEFAULT 'approved',
 approved_by BIGINT UNSIGNED NOT NULL,
 approved_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 completed_by BIGINT UNSIGNED NULL,
 completed_at DATETIME(3) NULL,
 transfer_ref VARCHAR(100) NULL,
 proof_url VARCHAR(500) NULL,
 CONSTRAINT fk_or_order FOREIGN KEY (order_id) REFERENCES orders(id),
 CONSTRAINT fk_or_complaint FOREIGN KEY (complaint_id) REFERENCES complaints(id),
 CONSTRAINT fk_or_approver FOREIGN KEY (approved_by) REFERENCES users(id),
 CONSTRAINT fk_or_completer FOREIGN KEY (completed_by) REFERENCES users(id),
 CONSTRAINT ck_or_amount CHECK (amount > 0),
 CONSTRAINT ck_or_state CHECK (status_code IN ('approved','completed')),
 CONSTRAINT ck_or_complete CHECK ((status_code='approved' AND completed_by IS NULL AND completed_at IS NULL AND transfer_ref IS NULL AND proof_url IS NULL) OR
  (status_code='completed' AND completed_by IS NOT NULL AND completed_at IS NOT NULL AND transfer_ref IS NOT NULL AND proof_url IS NOT NULL AND CHAR_LENGTH(TRIM(transfer_ref)) > 0 AND CHAR_LENGTH(TRIM(proof_url)) > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

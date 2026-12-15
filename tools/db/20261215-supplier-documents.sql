-- Chay tren database duoc chon; runner CapNhatChungTu.java kiem tra schema va sao luu truoc.
-- DDL MySQL tu COMMIT. File nay danh cho schema chua co cac cot/check duoi day.
ALTER TABLE suppliers
    ADD COLUMN contract_url VARCHAR(500) NULL DEFAULT NULL,
    ADD COLUMN contract_signed_on DATE NULL DEFAULT NULL,
    ADD COLUMN contract_valid_to DATE NULL DEFAULT NULL,
    ADD CONSTRAINT ck_suppliers_contract_https CHECK (contract_url IS NULL OR LEFT(CAST(contract_url AS BINARY), 8) = _binary'https://'),
    ADD CONSTRAINT ck_suppliers_contract_dates CHECK (contract_signed_on IS NULL OR contract_valid_to IS NULL OR contract_valid_to >= contract_signed_on);

ALTER TABLE purchase_receipts
    ADD COLUMN document_url VARCHAR(500) NULL DEFAULT NULL,
    ADD COLUMN supplier_delivered_on DATE NULL DEFAULT NULL,
    ADD CONSTRAINT ck_purchase_receipts_document_https CHECK (document_url IS NULL OR LEFT(CAST(document_url AS BINARY), 8) = _binary'https://');

-- Momento en que se calculó cada sugerencia de la revisión diaria (contracts/api.md "generadaEn").
ALTER TABLE sugerencia ADD COLUMN generada_en TIMESTAMP WITH TIME ZONE;

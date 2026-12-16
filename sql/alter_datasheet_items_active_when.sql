-- 기준 항목의 슬롯이 선택됐을 때만 이 항목을 검사 대상으로 본다.
IF COL_LENGTH('datasheet_items', 'active_when_item_id') IS NULL
BEGIN
    ALTER TABLE datasheet_items ADD active_when_item_id BIGINT NULL;
END
GO

IF COL_LENGTH('datasheet_items', 'active_when_slot_index') IS NULL
BEGIN
    ALTER TABLE datasheet_items ADD active_when_slot_index INT NULL;
END
GO

-- FM-8900S 스프리어스: 일문사양/영문사양 슬롯이 있는 항목을 기준으로, 고른 쪽만 측정
UPDATE src
SET input_type = 'CIRCLE'
FROM datasheet_items src
JOIN datasheets d ON d.id = src.datasheet_id
WHERE d.name LIKE N'FM-8900S%'
  AND EXISTS (
      SELECT 1 FROM datasheet_item_slots s
      WHERE s.item_id = src.id AND s.label = N'일문사양'
  )
  AND EXISTS (
      SELECT 1 FROM datasheet_item_slots s
      WHERE s.item_id = src.id AND s.label = N'영문사양'
  );
GO

UPDATE child
SET active_when_item_id = src.id,
    active_when_slot_index = slot.slot_index
FROM datasheet_items child
JOIN datasheets d ON d.id = child.datasheet_id
JOIN datasheet_items src ON src.datasheet_id = child.datasheet_id
JOIN datasheet_item_slots slot
    ON slot.item_id = src.id
   AND slot.label = N'일문사양'
WHERE d.name LIKE N'FM-8900S%'
  AND child.label LIKE N'2-1.일문 %'
  AND EXISTS (
      SELECT 1 FROM datasheet_item_slots s
      WHERE s.item_id = src.id AND s.label = N'영문사양'
  );
GO

UPDATE child
SET active_when_item_id = src.id,
    active_when_slot_index = slot.slot_index
FROM datasheet_items child
JOIN datasheets d ON d.id = child.datasheet_id
JOIN datasheet_items src ON src.datasheet_id = child.datasheet_id
JOIN datasheet_item_slots slot
    ON slot.item_id = src.id
   AND slot.label = N'영문사양'
WHERE d.name LIKE N'FM-8900S%'
  AND child.label LIKE N'2-1.영문 %'
  AND EXISTS (
      SELECT 1 FROM datasheet_item_slots s
      WHERE s.item_id = src.id AND s.label = N'일문사양'
  );
GO

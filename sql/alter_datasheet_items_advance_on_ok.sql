-- OK 판정 시 다음 항목으로 자동 이동 (1=넘어감, 0=머무름). 기존 항목은 지금처럼 넘어가게 1.
IF COL_LENGTH('datasheet_items', 'advance_on_ok') IS NULL
BEGIN
    ALTER TABLE datasheet_items
        ADD advance_on_ok BIT NOT NULL
            CONSTRAINT DF_datasheet_items_advance_on_ok DEFAULT (1);
END
GO

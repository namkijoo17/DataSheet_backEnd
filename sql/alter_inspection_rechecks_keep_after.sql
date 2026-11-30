-- 재검사 이력: 이전값 유지/초기화 선택 + 재검사 후 값(이전/이후 비교용)
IF NOT EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('inspection_rechecks') AND name = 'keep_previous')
BEGIN
    ALTER TABLE inspection_rechecks
        ADD keep_previous BIT NOT NULL CONSTRAINT DF_inspection_rechecks_keep_previous DEFAULT (0);
END
GO

IF NOT EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('inspection_rechecks') AND name = 'after_summary')
BEGIN
    ALTER TABLE inspection_rechecks ADD after_summary NVARCHAR(300) NULL;
END
GO

IF NOT EXISTS (SELECT * FROM sys.columns WHERE object_id = OBJECT_ID('inspection_rechecks') AND name = 'after_at')
BEGIN
    ALTER TABLE inspection_rechecks ADD after_at DATETIME2 NULL;
END
GO

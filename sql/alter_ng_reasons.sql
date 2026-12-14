-- 항목별 NG 팝업 사유 목록 (줄바꿈으로 구분)
IF COL_LENGTH('datasheet_items', 'ng_reasons') IS NULL
BEGIN
    ALTER TABLE datasheet_items ADD ng_reasons NVARCHAR(4000) NULL;
END
GO

-- 검사 중 NG 팝업에서 고른 사유
IF COL_LENGTH('inspection_answers', 'ng_reason') IS NULL
BEGIN
    ALTER TABLE inspection_answers ADD ng_reason NVARCHAR(200) NULL;
END
GO

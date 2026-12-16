-- 같은 값을 두 번째 칸에도 적을 때 쓰는 위치. 없으면 NULL.
IF COL_LENGTH('datasheet_items', 'pdf_page_2') IS NULL
BEGIN
    ALTER TABLE datasheet_items ADD
        pdf_page_2   INT NULL,
        pos_x_2      DECIMAL(10,2) NULL,
        pos_y_2      DECIMAL(10,2) NULL,
        pos_width_2  DECIMAL(10,2) NULL,
        pos_height_2 DECIMAL(10,2) NULL;
END
GO

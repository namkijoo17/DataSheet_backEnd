package com.datasheet.backend.datasheet.dto;

import com.datasheet.backend.datasheet.InputType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class DatasheetItemUpsertRequest {

	@Size(max = 100)
	private String groupName;

	@NotBlank
	@Size(max = 200)
	private String label;

	private boolean inspectionItem = true;

	private boolean array = false;

	private Integer arraySize;

	@NotNull
	private InputType inputType;

	@Size(max = 20)
	private String unit;

	private Integer decimalPlaces;

	private BigDecimal minValue;

	private BigDecimal maxValue;

	private boolean allowNegative = false;

	private boolean required = true;

	private boolean skippable = false;

	/** OK 판정 시 다음 항목으로 넘어갈지. 생략하면 기존처럼 넘어간다. */
	private boolean advanceOnOk = true;

	/** 이 기준 항목의 슬롯이 선택됐을 때만 검사에 넣는다. 둘 다 없으면 항상 검사 */
	private Long activeWhenItemId;

	private Integer activeWhenSlotIndex;

	/** NG 팝업에서 고를 사유. 비어 있으면 사유 선택을 묻지 않는다. null 이면 기존 목록을 유지한다. */
	@Size(max = 20)
	private List<@Size(max = 100) String> ngReasons;

	@Size(max = 500)
	private String formula;

	@Size(max = 500)
	private String specDescription;

	private Integer sortOrder;

	private int pdfPage = 1;

	@NotNull
	private BigDecimal posX;

	@NotNull
	private BigDecimal posY;

	private BigDecimal posWidth;

	private BigDecimal posHeight;

	/** 같은 값을 한 번 더 적을 위치. 셋 다 없으면 두 번째 위치를 지운다. */
	private Integer pdfPage2;

	private BigDecimal posX2;

	private BigDecimal posY2;

	private BigDecimal posWidth2;

	private BigDecimal posHeight2;

	@Valid
	private List<DatasheetItemSlotRequest> slots = new ArrayList<>();

	/** 숫자 항목: 기종 등 다른 항목 슬롯에 따른 min/max */
	@Valid
	private List<DatasheetItemRangeRuleRequest> rangeRules = new ArrayList<>();
}

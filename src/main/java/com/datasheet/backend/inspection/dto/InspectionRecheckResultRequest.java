package com.datasheet.backend.inspection.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 재검사 후 입력된 값(요약) 기록 요청 */
@Getter
@Setter
@NoArgsConstructor
public class InspectionRecheckResultRequest {

	/** 재검사 후 값 요약. 비어 있으면 값이 비워진 것으로 본다. */
	@Size(max = 300)
	private String afterSummary;
}

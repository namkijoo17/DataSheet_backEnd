package com.datasheet.backend.inspection.dto;

import com.datasheet.backend.inspection.InspectionRecheck;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class InspectionRecheckResponse {

	private Long itemId;
	private String itemLabel;
	private String reason;
	private String previousSummary;
	/** 이전 값 유지 여부 (false 면 초기화 후 재검사) */
	private boolean keepPrevious;
	/** 재검사 후 값 요약 (아직 입력 전이면 null) */
	private String afterSummary;
	private LocalDateTime afterAt;
	private String inspector;
	private LocalDateTime createdAt;

	public static InspectionRecheckResponse from(InspectionRecheck recheck) {
		return InspectionRecheckResponse.builder()
				.itemId(recheck.getDatasheetItemId())
				.itemLabel(recheck.getItemLabel())
				.reason(recheck.getReason())
				.previousSummary(recheck.getPreviousSummary())
				.keepPrevious(recheck.isKeepPrevious())
				.afterSummary(recheck.getAfterSummary())
				.afterAt(recheck.getAfterAt())
				.inspector(recheck.getInspector())
				.createdAt(recheck.getCreatedAt())
				.build();
	}
}

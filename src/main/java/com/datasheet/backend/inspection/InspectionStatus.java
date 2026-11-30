package com.datasheet.backend.inspection;

public enum InspectionStatus {
	/** 진행 중 */
	IN_PROGRESS,
	/** 보류: 사용자가 '보류'로 잠시 중단한 검사 (이어하기하면 다시 진행 중) */
	ON_HOLD,
	COMPLETED
}

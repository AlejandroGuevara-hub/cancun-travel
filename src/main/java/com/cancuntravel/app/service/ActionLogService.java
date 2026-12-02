package com.cancuntravel.app.service;

import com.cancuntravel.app.domain.ActionLog;
import com.cancuntravel.app.repository.ActionLogRepository;
import org.springframework.stereotype.Service;

@Service
public class ActionLogService {
	private final ActionLogRepository logs;
	public ActionLogService(ActionLogRepository logs) { this.logs = logs; }
	public void record(String username, String action, String details) {
		logs.save(new ActionLog(username == null || username.isBlank() ? "sistema" : username, action, details));
	}
}

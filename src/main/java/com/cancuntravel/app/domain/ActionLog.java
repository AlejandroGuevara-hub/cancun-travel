package com.cancuntravel.app.domain;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
public class ActionLog {
	@Id @GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(nullable = false)
	private LocalDateTime createdAt;
	@Column(nullable = false, length = 80)
	private String username;
	@Column(nullable = false, length = 60)
	private String action;
	@Column(nullable = false, length = 400)
	private String details;

	protected ActionLog() {}
	public ActionLog(String username, String action, String details) {
		this.username = username; this.action = action; this.details = details; this.createdAt = LocalDateTime.now();
	}
	public Long getId() { return id; }
	public LocalDateTime getCreatedAt() { return createdAt; }
	public String getUsername() { return username; }
	public String getAction() { return action; }
	public String getDetails() { return details; }
}

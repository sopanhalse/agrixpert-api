package com.agrixpert.experts.internal;

import com.agrixpert.experts.Availability;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Weekly working hours of experts, in Indian time (spec 3.7). */
@Component
class WorkingHours {

	static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

	private final JdbcClient jdbc;

	WorkingHours(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	List<WorkingDay> of(UUID expertId) {
		return jdbc.sql("""
				select weekday, start_time, end_time from expert_working_hours where expert_id = :id order by weekday""")
			.param("id", expertId)
			.query((rs, n) -> new WorkingDay(rs.getInt("weekday"), rs.getObject("start_time", LocalTime.class),
					rs.getObject("end_time", LocalTime.class)))
			.list();
	}

	void replace(UUID expertId, List<WorkingDay> days) {
		jdbc.sql("delete from expert_working_hours where expert_id = :id").param("id", expertId).update();
		for (WorkingDay day : days) {
			jdbc.sql("""
					insert into expert_working_hours (expert_id, weekday, start_time, end_time)
					values (:id, :weekday, cast(:from as time), cast(:to as time))""")
				.param("id", expertId)
				.param("weekday", day.weekday())
				.param("from", day.from().toString())
				.param("to", day.to().toString())
				.update();
		}
	}

	/** What farmers see: the expert's own choice during working hours, offline outside them. */
	static Availability effective(Availability chosen, List<WorkingDay> days, Instant now) {
		ZonedDateTime local = now.atZone(INDIA);
		boolean working = days.isEmpty() || days.stream()
			.anyMatch(d -> d.weekday() == local.getDayOfWeek().getValue() && !local.toLocalTime().isBefore(d.from())
					&& local.toLocalTime().isBefore(d.to()));
		return working ? chosen : Availability.OFFLINE;
	}

	/** The next time a working period starts, or null if the expert set no hours. */
	static Instant nextStart(List<WorkingDay> days, Instant now) {
		LocalDate today = now.atZone(INDIA).toLocalDate();
		for (int i = 0; i <= 7; i++) {
			LocalDate date = today.plusDays(i);
			for (WorkingDay day : days) {
				Instant start = date.atTime(day.from()).atZone(INDIA).toInstant();
				if (day.weekday() == date.getDayOfWeek().getValue() && start.isAfter(now)) {
					return start;
				}
			}
		}
		return null;
	}
}

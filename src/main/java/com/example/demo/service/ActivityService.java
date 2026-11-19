package com.example.demo.service;

import com.example.demo.model.ActivityEvent;
import com.example.demo.repository.ActivityEventRepository;
import org.springframework.stereotype.Service;

@Service
public class ActivityService {

    private final ActivityEventRepository events;

    public ActivityService(ActivityEventRepository events) {
        this.events = events;
    }

    public void record(Long projectId, Long taskId, String actor, String type, String summary) {
        if (projectId == null) return;
        ActivityEvent e = new ActivityEvent();
        e.setProjectId(projectId);
        e.setTaskId(taskId);
        e.setActor(actor);
        e.setType(type);
        e.setSummary(summary);
        events.save(e);
    }
}

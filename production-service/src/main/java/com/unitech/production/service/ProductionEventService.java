package com.unitech.production.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.production.entity.ProductionEvent;
import com.unitech.production.repository.ProductionEventRepository;

@Service
public class ProductionEventService {

    private final ProductionEventRepository eventRepository;

    public ProductionEventService(ProductionEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordEvent(Long orderId, String orderNumber, String eventType, String actorId, String remarks) {
        ProductionEvent event = new ProductionEvent();
        event.setOrderId(orderId);
        event.setOrderNumber(orderNumber);
        event.setEventType(eventType);
        event.setActorId(actorId != null && !actorId.isBlank() ? actorId : "SYSTEM");
        event.setRemarks(remarks);
        eventRepository.save(event);
    }
}

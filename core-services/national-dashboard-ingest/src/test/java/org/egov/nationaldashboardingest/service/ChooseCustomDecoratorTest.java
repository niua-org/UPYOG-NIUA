package org.egov.nationaldashboardingest.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class ChooseCustomDecoratorTest {

    @Test
    void loadsPlaceholderBean() {
        assertNotNull(new ChooseCustomDecorator());
    }
}
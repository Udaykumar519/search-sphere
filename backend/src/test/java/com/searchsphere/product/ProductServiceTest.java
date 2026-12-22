package com.searchsphere.product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository repository;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private ProductService service;

    @Test
    void findingUnknownIdThrows() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(999))
                .isInstanceOf(ProductNotFoundException.class)
                .hasMessage("Product 999 was not found");
    }

    @Test
    void updatingUnknownIdThrowsAndSavesNothing() {
        when(repository.findById(999L)).thenReturn(Optional.empty());
        ProductRequest request = new ProductRequest("Name", "Description", "Brand", "Category",
                BigDecimal.TEN, 4.0, true, List.of());

        assertThatThrownBy(() -> service.update(999, request)).isInstanceOf(ProductNotFoundException.class);
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }
}

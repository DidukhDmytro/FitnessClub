package com.example.fitnessclub.web.mapper;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.example.fitnessclub.web.error.InvalidPaginationException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PageableMapper {

    public static final String DEFAULT_PAGE_PARAMETER = "0";
    public static final String DEFAULT_SIZE_PARAMETER = "20";

    private static final int MIN_PAGE = 0;
    private static final int MIN_SIZE = 1;
    private static final int MAX_SIZE = 50;
    private static final String ASCENDING = "asc";
    private static final String DESCENDING = "desc";

    public Pageable toPageable(int page, int size, List<String> sortParameters, Set<String> allowedProperties) {
        if (page < MIN_PAGE || size < MIN_SIZE || size > MAX_SIZE) {
            throw new InvalidPaginationException();
        }

        Sort sort = Sort.unsorted();
        if (sortParameters != null) {
            for (String sortParameter : sortParameters) {
                sort = sort.and(parseSort(sortParameter, allowedProperties));
            }
        }
        return PageRequest.of(page, size, sort);
    }

    private Sort parseSort(String sortParameter, Set<String> allowedProperties) {
        String[] parts = sortParameter.split(",", -1);
        String property = parts[0].trim();
        if (parts.length > 2 || property.isEmpty() || !allowedProperties.contains(property)) {
            throw new InvalidPaginationException();
        }

        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            String directionValue = parts[1].trim().toLowerCase(Locale.ROOT);
            direction = switch (directionValue) {
                case ASCENDING -> Sort.Direction.ASC;
                case DESCENDING -> Sort.Direction.DESC;
                default -> throw new InvalidPaginationException();
            };
        }
        return Sort.by(direction, property);
    }
}

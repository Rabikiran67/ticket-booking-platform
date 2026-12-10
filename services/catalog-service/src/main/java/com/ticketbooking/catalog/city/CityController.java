package com.ticketbooking.catalog.city;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cities")
public class CityController {

    private final CityQueryService cityQueryService;

    public CityController(CityQueryService cityQueryService) {
        this.cityQueryService = cityQueryService;
    }

    @GetMapping
    public CitiesResponse list() {
        return cityQueryService.list();
    }
}

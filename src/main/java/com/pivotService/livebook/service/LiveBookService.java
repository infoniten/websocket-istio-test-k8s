package com.pivotService.livebook.service;

import com.pivotService.livebook.dto.LiveBookDto;

import java.util.List;

public interface LiveBookService {

    LiveBookDto create(LiveBookDto request);

    List<LiveBookDto> findAll();
}

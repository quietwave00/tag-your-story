package com.tagnote.core.domain.usertag.service;

import com.tagnote.core.domain.user.UserEntity;
import com.tagnote.core.domain.usertag.UserTagEntity;
import com.tagnote.core.domain.usertag.UserTagVisibility;
import com.tagnote.core.domain.usertag.repository.UserTagRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserTagService {

    private final UserTagRepository userTagRepository;

    public List<UserTagEntity> makeUserTagList(UserEntity owner, List<String> userTagNameList) {
        return makeUserTags(owner, userTagNameList.stream()
                .map(name -> new UserTagSpec(name, UserTagVisibility.PUBLIC))
                .toList());
    }

    /*
     * (owner, name) exact-name find-or-create. 기존 태그는 visibility를 바꾸지 않고 재사용하며,
     * 신규 태그만 요청 visibility(기본 PUBLIC)로 생성한다. 같은 요청의 같은 이름은 처음 값을 사용한다.
     */
    public List<UserTagEntity> makeUserTags(UserEntity owner, List<UserTagSpec> specs) {
        LinkedHashMap<String, UserTagVisibility> visibilityByName = new LinkedHashMap<>();
        for (UserTagSpec spec : specs) {
            validateName(spec.name());
            visibilityByName.putIfAbsent(spec.name(), spec.visibilityOrDefault());
        }

        if (visibilityByName.isEmpty()) {
            return List.of();
        }

        List<String> names = List.copyOf(visibilityByName.keySet());
        Map<String, UserTagEntity> userTagByName = userTagRepository
                .findAllByOwner_UserIdAndNameIn(owner.getUserId(), names)
                .stream()
                .collect(Collectors.toMap(UserTagEntity::getName, Function.identity()));

        List<UserTagEntity> newUserTags = names.stream()
                .filter(name -> !userTagByName.containsKey(name))
                .map(name -> UserTagEntity.create(owner, name, visibilityByName.get(name)))
                .toList();
        if (!newUserTags.isEmpty()) {
            userTagRepository.saveAllAndFlush(newUserTags);
            newUserTags.forEach(userTag -> userTagByName.put(userTag.getName(), userTag));
        }

        return names.stream().map(userTagByName::get).toList();
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("User tag name must not be blank");
        }
    }
}

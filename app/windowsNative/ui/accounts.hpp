#pragma once

int queryAccounts(int action, const char* codeOrId, const char* provider, int userId,
    int (*isCurrent)(void*), void* context, char** result) noexcept;
void freeAccountRows(char* result) noexcept;

using WriteCourse = int (*)(void*, int, const char*, const char*, long long, long long);
using PopulateCourses = int (*)(void*, WriteCourse, void*);
int replaceCourses(const char* owner, long long timestamp, int (*isCurrent)(void*),
    PopulateCourses populate, void* context) noexcept;
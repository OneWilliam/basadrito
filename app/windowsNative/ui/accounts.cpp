#include "accounts.hpp"
#include "academic_schema.hpp"

#include <windows.h>
#include <objbase.h>
#include <winsqlite/winsqlite3.h>

#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <memory>
#include <limits>
#include <optional>
#include <stdexcept>
#include <string>
#include <string_view>

namespace fs = std::filesystem;

class Sqlite {
    HMODULE library = LoadLibraryExW(L"winsqlite3.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32);

    template<class T>
    T symbol(const char* name) {
        if (!library) throw std::runtime_error("SQLite de Windows no disponible");
        const auto proc = GetProcAddress(library, name);
        if (!proc) throw std::runtime_error("Falta una función de SQLite");
        return reinterpret_cast<T>(proc);
    }

public:
    decltype(&sqlite3_open16) open = symbol<decltype(open)>("sqlite3_open16");
    decltype(&sqlite3_close) close = symbol<decltype(close)>("sqlite3_close");
    decltype(&sqlite3_exec) execute = symbol<decltype(execute)>("sqlite3_exec");
    decltype(&sqlite3_prepare_v2) prepare = symbol<decltype(prepare)>("sqlite3_prepare_v2");
    decltype(&sqlite3_bind_text) bindText = symbol<decltype(bindText)>("sqlite3_bind_text");
    decltype(&sqlite3_bind_int) bindInt = symbol<decltype(bindInt)>("sqlite3_bind_int");
    decltype(&sqlite3_bind_int64) bindLong = symbol<decltype(bindLong)>("sqlite3_bind_int64");
    decltype(&sqlite3_bind_null) bindNull = symbol<decltype(bindNull)>("sqlite3_bind_null");
    decltype(&sqlite3_column_int64) longNumber = symbol<decltype(longNumber)>("sqlite3_column_int64");
    decltype(&sqlite3_column_type) type = symbol<decltype(type)>("sqlite3_column_type");
    decltype(&sqlite3_step) step = symbol<decltype(step)>("sqlite3_step");
    decltype(&sqlite3_column_text) text = symbol<decltype(text)>("sqlite3_column_text");
    decltype(&sqlite3_column_int) integer = symbol<decltype(integer)>("sqlite3_column_int");
    decltype(&sqlite3_finalize) finalize = symbol<decltype(finalize)>("sqlite3_finalize");
    decltype(&sqlite3_busy_timeout) busyTimeout = symbol<decltype(busyTimeout)>("sqlite3_busy_timeout");

    static Sqlite& get() {
        static Sqlite api;
        return api;
    }
};

static void check(int code) {
    if (code != SQLITE_OK) throw std::runtime_error("No se pudo utilizar la base académica");
}

class Statement {
    Sqlite& api = Sqlite::get();
    std::unique_ptr<sqlite3_stmt, decltype(&sqlite3_finalize)> statement{nullptr, api.finalize};

public:
    Statement(sqlite3* database, const char* sql) {
        sqlite3_stmt* result = nullptr;
        check(api.prepare(database, sql, -1, &result, nullptr));
        statement.reset(result);
    }

    void bind(int index, const char* value) { check(api.bindText(statement.get(), index, value, -1, SQLITE_TRANSIENT)); }
    void bind(int index, int value) { check(api.bindInt(statement.get(), index, value)); }

    void bind(int index, long long value) { check(api.bindLong(statement.get(), index, value)); }
    void bindDate(int index, long long value) {
        if (value == std::numeric_limits<long long>::min()) check(api.bindNull(statement.get(), index));
        else bind(index, value);
    }

    long long longNumber(int column) { return api.longNumber(statement.get(), column); }
    std::string dateJson(int column) {
        if (api.type(statement.get(), column) == SQLITE_NULL) return "null";
        return std::to_string(longNumber(column));
    }

    bool row() {
        const auto code = api.step(statement.get());
        if (code != SQLITE_ROW && code != SQLITE_DONE) check(code);
        return code == SQLITE_ROW;
    }

    std::string text(int column) {
        const auto result = api.text(statement.get(), column);
        if (!result) throw std::runtime_error("La base devolvió una cuenta incompleta");
        return reinterpret_cast<const char*>(result);
    }

    int number(int column) { return api.integer(statement.get(), column); }
};

class Database {
    Sqlite& api = Sqlite::get();
    std::unique_ptr<sqlite3, decltype(&sqlite3_close)> database{nullptr, api.close};

public:
    Database() {
        const auto profile = _wgetenv(L"LOCALAPPDATA");
        if (!profile || !*profile) throw std::runtime_error("No está disponible el perfil local");
        const auto beta = _wgetenv(L"BASADRITO_DESKTOP_BETA");
        const auto dir = fs::path(profile) / (beta && std::wstring_view(beta) == L"1" ? L"BasadritoBetaData" : L"Basadrito");
        fs::create_directories(dir);
        sqlite3* handle = nullptr;
        const auto status = api.open((dir / L"academic-cache.db").c_str(), &handle);
        database.reset(handle);
        check(status);
        check(api.busyTimeout(handle, 2500));
        execute("PRAGMA foreign_keys = ON");

        const auto version = readVersion();
        if (version == academicVersion) return;
        execute("BEGIN IMMEDIATE");
        try {
            switch (readVersion()) {
                case academicVersion: break;
                case 0: {
                    Statement existing(get(), "SELECT 1 FROM sqlite_schema WHERE type='table' LIMIT 1");
                    if (existing.row()) throw std::runtime_error("La base existente no tiene una versión compatible");
                    execute(academicSchema);
                    break;
                }
                case 5:
                    execute("ALTER TABLE academic_snapshots ADD COLUMN tasksPartial INTEGER NOT NULL DEFAULT 0");
                    [[fallthrough]];
                case 6:
                case 7:
                case 8:
                    execute("ALTER TABLE academic_tasks ADD COLUMN description TEXT NOT NULL DEFAULT ''");
                    [[fallthrough]];
                case 9:
                    execute("ALTER TABLE academic_snapshots ADD COLUMN attendancePeriodId TEXT NOT NULL DEFAULT ''");
                    execute("ALTER TABLE academic_attendance ADD COLUMN periodId TEXT NOT NULL DEFAULT ''");
                    execute("ALTER TABLE academic_attendance ADD COLUMN periodLabel TEXT NOT NULL DEFAULT ''");
                    execute("CREATE INDEX IF NOT EXISTS index_academic_attendance_accountKey_periodId_course "
                        "ON academic_attendance (accountKey, periodId, course)");
                    execute(academicSchema);
                    break;
                default: throw std::runtime_error("La versión de la base local requiere otra migración");
            }
            execute(("PRAGMA user_version = " + std::to_string(academicVersion)).c_str());
            execute("COMMIT");
        } catch (...) {
            rollback();
            throw;
        }
    }

    int readVersion() {
        Statement version(get(), "PRAGMA user_version");
        if (!version.row()) throw std::runtime_error("Sin versión de la base académica");
        return version.number(0);
    }

    sqlite3* get() { return database.get(); }

    void execute(const char* sql) { check(api.execute(get(), sql, nullptr, nullptr, nullptr)); }

    void rollback() noexcept { api.execute(get(), "ROLLBACK", nullptr, nullptr, nullptr); }
};

struct Account {
    std::string id;
    std::string code;
};

static std::string jsonString(std::string_view text) {
    const char digits[] = "0123456789abcdef";
    std::string output(1, '"');
    for (const unsigned char ch : text) {
        if (ch == '"' || ch == '\\') output += '\\';
        if (ch < 32) {
            output += "\\u00";
            output += digits[ch >> 4];
            output += digits[ch & 15];
        } else {
            output += static_cast<char>(ch);
        }
    }
    return output + '"';
}

static std::string json(const Account& account) {
    return "{\"id\":" + jsonString(account.id) + ",\"code\":" + jsonString(account.code) + "}";
}

static std::optional<Account> byCode(Database& database, const char* code) {
    Statement statement(database.get(), "SELECT id, universityCode FROM accounts WHERE universityCode = ?");
    statement.bind(1, code);
    if (!statement.row()) return std::nullopt;
    return Account{statement.text(0), statement.text(1)};
}

static std::optional<Account> byMoodle(Database& database, const char* provider, int userId) {
    Statement statement(database.get(), "SELECT a.id, a.universityCode FROM accounts a "
        "JOIN moodle_identities m ON a.id=m.accountId WHERE m.provider=? AND m.userId=?");
    statement.bind(1, provider);
    statement.bind(2, userId);
    if (!statement.row()) return std::nullopt;
    return Account{statement.text(0), statement.text(1)};
}

static Account createAccount(Database& database, const char* code) {
    GUID id{};
    if (FAILED(CoCreateGuid(&id))) throw std::runtime_error("No se pudo crear el identificador local");
    wchar_t buffer[39]{};
    if (StringFromGUID2(id, buffer, 39) != 39) throw std::runtime_error("Identificador local incompleto");
    std::string local(36, char{});
    if (WideCharToMultiByte(CP_UTF8, WC_ERR_INVALID_CHARS, buffer + 1, 36, local.data(), 36, nullptr, nullptr) != 36) {
        throw std::runtime_error("No se pudo convertir el identificador local");
    }
    Statement insert(database.get(), "INSERT INTO accounts(id, universityCode) VALUES (?,?)");
    insert.bind(1, local.c_str());
    insert.bind(2, code);
    insert.row();
    return {local, code};
}

static void setOutput(char** output, const std::string& value) {
    auto data = std::unique_ptr<char, decltype(&std::free)>(
        static_cast<char*>(std::malloc(value.size() + 1)), std::free);
    if (!data) throw std::bad_alloc();
    std::memcpy(data.get(), value.c_str(), value.size() + 1);
    *output = data.release();
}

static int writeAccount(Database& database, int action, const char* codeOrId, const char* provider,
    int userId, int (*isCurrent)(void*), void* context, char** result) {
    database.execute("BEGIN IMMEDIATE");
    try {
        if (!isCurrent(context)) {
            database.rollback();
            return 2;
        }
        std::string reply = "null";
        if (action == 3) {
            Statement statement(database.get(), "DELETE FROM accounts WHERE id=?");
            statement.bind(1, codeOrId);
            statement.row();
        } else {
            const auto linked = byMoodle(database, provider, userId);
            if (linked && linked->code != codeOrId) {
                database.rollback();
                return 1;
            }
            auto account = byCode(database, codeOrId);
            if (!account) account = createAccount(database, codeOrId);

            Statement previous(database.get(), "SELECT userId FROM moodle_identities WHERE accountId=? AND provider=?");
            previous.bind(1, account->id.c_str());
            previous.bind(2, provider);
            if (previous.row()) {
                if (previous.number(0) != userId) {
                    database.rollback();
                    return 1;
                }
            } else {
                Statement insert(database.get(), "INSERT INTO moodle_identities(provider,userId,accountId) VALUES (?,?,?)");
                insert.bind(1, provider);
                insert.bind(2, userId);
                insert.bind(3, account->id.c_str());
                insert.row();
            }
            reply = json(*account);
        }
        if (!isCurrent(context)) {
            database.rollback();
            return 2;
        }
        setOutput(result, reply);
        database.execute("COMMIT");
        return 0;
    } catch (...) {
        database.rollback();
        freeAccountRows(*result);
        *result = nullptr;
        throw;
    }
}

static void deleteCourseCache(Database& database, const char* owner) {
    Statement courses(database.get(), "DELETE FROM courses WHERE accountId=?");
    courses.bind(1, owner);
    courses.row();
    Statement snapshots(database.get(), "DELETE FROM course_snapshots WHERE accountId=?");
    snapshots.bind(1, owner);
    snapshots.row();
}

static std::string readCourseCache(Database& database, const char* owner) {
    Statement snapshot(database.get(), "SELECT updatedAtMillis FROM course_snapshots WHERE accountId=?");
    snapshot.bind(1, owner);
    if (!snapshot.row()) return "null";
    auto json = "{\"updatedAtMillis\":" + std::to_string(snapshot.longNumber(0)) + ",\"courses\":[";
    Statement query(database.get(), "SELECT courseId,name,shortName,startsAtEpochSeconds,endsAtEpochSeconds "
        "FROM courses WHERE accountId=? ORDER BY position");
    query.bind(1, owner);
    bool first = true;
    while (query.row()) {
        if (!first) json += ',';
        first = false;
        json += "{\"id\":" + std::to_string(query.number(0)) + ",\"name\":" + jsonString(query.text(1)) +
            ",\"shortName\":" + jsonString(query.text(2)) + ",\"startsAtEpochSeconds\":" + query.dateJson(3) +
            ",\"endsAtEpochSeconds\":" + query.dateJson(4) + "}";
    }
    return json + "]}";
}

struct CourseWriter {
    Database& database;
    const char* owner;
    int order = 0;
};

static int writeCourse(void* raw, int id, const char* name, const char* shortName,
    long long starts, long long ends) noexcept {
    try {
        auto& writer = *static_cast<CourseWriter*>(raw);
        Statement insert(writer.database.get(), "INSERT INTO courses "
            "(accountId,courseId,name,shortName,position,startsAtEpochSeconds,endsAtEpochSeconds) VALUES (?,?,?,?,?,?,?)");
        insert.bind(1, writer.owner);
        insert.bind(2, id);
        insert.bind(3, name);
        insert.bind(4, shortName);
        insert.bind(5, writer.order++);
        insert.bindDate(6, starts);
        insert.bindDate(7, ends);
        insert.row();
        return 0;
    } catch (const std::exception&) { return -1; }
}

int replaceCourses(const char* owner, long long timestamp, int (*isCurrent)(void*),
    PopulateCourses populate, void* context) noexcept {
    if (!owner || !isCurrent || !populate) return -1;
    try {
        Database database;
        database.execute("BEGIN IMMEDIATE");
        try {
            if (!isCurrent(context)) {
                database.rollback();
                return 2;
            }
            deleteCourseCache(database, owner);
            CourseWriter sender{database, owner};
            if (populate(context, writeCourse, &sender) != 0) throw std::runtime_error("No se pudieron guardar los cursos");
            Statement snapshot(database.get(), "INSERT INTO course_snapshots(accountId,updatedAtMillis) VALUES (?,?)");
            snapshot.bind(1, owner);
            snapshot.bind(2, timestamp);
            snapshot.row();
            if (!isCurrent(context)) {
                database.rollback();
                return 2;
            }
            database.execute("COMMIT");
            return 0;
        } catch (...) {
            database.rollback();
            throw;
        }
    } catch (const std::exception&) { return -1; }
}

int queryAccounts(int action, const char* codeOrId, const char* provider, int userId,
    int (*isCurrent)(void*), void* context, char** result) noexcept {
    if (!result) return -1;
    *result = nullptr;
    try {
        Database database;
        switch (action) {
            case 0: {
                Statement statement(database.get(), "SELECT id, universityCode FROM accounts ORDER BY universityCode");
                std::string list = "[";
                while (statement.row()) {
                    if (list.size() > 1) list += ',';
                    list += json({statement.text(0), statement.text(1)});
                }
                setOutput(result, list + ']');
                return 0;
            }
            case 1: {
                if (!provider || userId <= 0) return -1;
                const auto account = byMoodle(database, provider, userId);
                setOutput(result, account ? json(*account) : "null");
                return 0;
            }
            case 2:
                if (!provider || userId <= 0) return -1;
                [[fallthrough]];
            case 3:
                if (!isCurrent || !codeOrId) return -1;
                return writeAccount(database, action, codeOrId, provider, userId, isCurrent, context, result);
            case 4:
                if (!codeOrId) return -1;
                setOutput(result, readCourseCache(database, codeOrId));
                return 0;
            case 5:
                if (!codeOrId) return -1;
                database.execute("BEGIN IMMEDIATE");
                try {
                    deleteCourseCache(database, codeOrId);
                    setOutput(result, "null");
                    database.execute("COMMIT");
                } catch (...) {
                    database.rollback();
                    freeAccountRows(*result);
                    *result = nullptr;
                    throw;
                }
                return 0;
            default: return -1;
        }
    } catch (const std::exception&) {
        return -1;
    }
}

void freeAccountRows(char* result) noexcept {
    std::free(result);
}

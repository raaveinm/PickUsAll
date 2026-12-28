#pragma once
#include <QObject>
#ifdef _WIN32
#include "picasso_api.h"
#else
#include "libpicasso_api.h"
#endif

class ProfileController final : public QObject {
    Q_OBJECT
public:
    Q_INVOKABLE QString numericId(const QString &query) const {
        if (query.contains(QChar::Null)) return {};
        auto bytes = query.toUtf8();
        const auto id = picasso_profile_id(bytes.data());
        return id ? QString::number(id) : QString{};
    }
};

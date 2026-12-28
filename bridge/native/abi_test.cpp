#ifdef _WIN32
#include "picasso_api.h"
#else
#include "libpicasso_api.h"
#endif

int main() {
    char profile[] = "https://steamcommunity.com/profiles/76561198000000043/";
    char vanity[] = "player";
    if (picasso_abi_version() != 1) return 1;
    if (picasso_profile_id(profile) != 76561198000000043LL) return 2;
    if (picasso_profile_id(nullptr) || picasso_profile_id(vanity)) return 3;
    return 0;
}

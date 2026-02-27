package com.example.pokeapi.data.repository

import android.content.Context
import com.example.pokeapi.data.local.AppDatabase
import com.example.pokeapi.data.local.entity.FavoritePokemon
import com.example.pokeapi.data.local.entity.PokemonEntity
import com.example.pokeapi.data.remote.RetrofitClient
import com.example.pokeapi.domain.model.PokemonDetail
import com.example.pokeapi.domain.model.PokemonItem
import com.example.pokeapi.domain.model.Stat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PokemonRepository(context: Context) {
    private val api = RetrofitClient.api
    private val db = AppDatabase.getDatabase(context)
    private val favoriteDao = db.favoriteDao()
    private val pokemonDao = db.pokemonDao()

    private val typeTranslations = mapOf(
        "normal" to "Normal",
        "fire" to "Fuego",
        "water" to "Agua",
        "electric" to "Eléctrico",
        "grass" to "Planta",
        "ice" to "Hielo",
        "fighting" to "Lucha",
        "poison" to "Veneno",
        "ground" to "Tierra",
        "flying" to "Volador",
        "psychic" to "Psíquico",
        "bug" to "Bicho",
        "rock" to "Roca",
        "ghost" to "Fantasma",
        "dragon" to "Dragón",
        "dark" to "Siniestro",
        "steel" to "Acero",
        "fairy" to "Hada"
    )

    private val statTranslations = mapOf(
        "hp" to "PS",
        "attack" to "Ataque",
        "defense" to "Defensa",
        "special-attack" to "At. Esp.",
        "special-defense" to "Def. Esp.",
        "speed" to "Velocidad"
    )

    suspend fun getPokemonList(limit: Int, offset: Int): List<PokemonItem> {
        val cached = pokemonDao.getPagedPokemon(limit, offset)
        if (cached.isNotEmpty()) {
            return cached.map { it.toDomain() }
        }

        return coroutineScope {
            val response = api.getPokemonList(limit, offset)
            val pokemonList = response.results.map { entry ->
                val id = entry.url.trimEnd('/').split("/").last().toInt()
                async {
                    val detail = api.getPokemonDetail(id)
                    val types = detail.types.map { typeSlot ->
                        typeTranslations[typeSlot.type.name]
                            ?: typeSlot.type.name.replaceFirstChar { it.uppercase() }
                    }
                    PokemonItem(
                        id = id,
                        name = entry.name.replaceFirstChar { it.uppercase() },
                        imageUrl = "https://raw.githubusercontent.com/PokeAPI/" +
                                "sprites/master/sprites/pokemon/" +
                                "other/official-artwork/$id.png",
                        types = types
                    )
                }
            }.awaitAll()
            
            // Guardar en cache local
            pokemonDao.insertAll(pokemonList.map { it.toEntity() })
            pokemonList
        }
    }

    suspend fun getAllPokemonList(total: Int): List<PokemonItem> {
        val count = pokemonDao.getCount()
        if (count >= total) {
            return pokemonDao.getAllPokemon().map { it.toDomain() }
        }
        
        // Si no están todos, los cargamos y guardamos
        return getPokemonList(total, 0)
    }

    private fun PokemonItem.toEntity() = PokemonEntity(
        id = id,
        name = name,
        imageUrl = imageUrl,
        types = types.joinToString(",")
    )

    private fun PokemonEntity.toDomain() = PokemonItem(
        id = id,
        name = name,
        imageUrl = imageUrl,
        types = types.split(",")
    )

    suspend fun getPokemonDetail(id: Int): PokemonDetail =
        coroutineScope {
            val detailDeferred = async { api.getPokemonDetail(id) }
            val speciesDeferred = async { api.getPokemonSpecies(id) }

            val response = detailDeferred.await()
            val species = speciesDeferred.await()

            val spanishName = species.names
                .firstOrNull { it.language.name == "es" }?.name
                ?: response.name.replaceFirstChar { it.uppercase() }

            val genus = species.genera
                .firstOrNull { it.language.name == "es" }?.genus
                ?: ""

            val description = species.flavorTextEntries
                .lastOrNull { it.language.name == "es" }
                ?.flavorText
                ?.replace("\n", " ")
                ?.replace("\u000c", " ")
                ?: ""

            PokemonDetail(
                id = response.id,
                name = spanishName,
                height = response.height,
                weight = response.weight,
                types = response.types.map { typeSlot ->
                    typeTranslations[typeSlot.type.name]
                        ?: typeSlot.type.name
                            .replaceFirstChar { it.uppercase() }
                },
                imageUrl = response.sprites.other
                    ?.officialArtwork?.frontDefault
                    ?: response.sprites.frontDefault ?: "",
                stats = response.stats.map { statSlot ->
                    Stat(
                        name = statTranslations[statSlot.stat.name]
                            ?: statSlot.stat.name,
                        value = statSlot.baseStat
                    )
                },
                genus = genus,
                description = description
            )
        }

    // Favoritos
    fun getFavorites(): Flow<List<PokemonItem>> {
        return favoriteDao.getAllFavorites().map { favorites ->
            favorites.map { fav ->
                PokemonItem(
                    id = fav.id,
                    name = fav.name,
                    imageUrl = fav.imageUrl,
                    types = emptyList() // O cargarlos si es necesario
                )
            }
        }
    }

    suspend fun toggleFavorite(pokemon: PokemonItem) {
        val isFav = favoriteDao.isFavorite(pokemon.id)
        if (isFav) {
            favoriteDao.deleteFavorite(FavoritePokemon(pokemon.id, pokemon.name, pokemon.imageUrl))
        } else {
            favoriteDao.insertFavorite(FavoritePokemon(pokemon.id, pokemon.name, pokemon.imageUrl))
        }
    }

    suspend fun isFavorite(id: Int): Boolean = favoriteDao.isFavorite(id)
}

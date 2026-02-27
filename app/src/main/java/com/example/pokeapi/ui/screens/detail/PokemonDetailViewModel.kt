package com.example.pokeapi.ui.screens.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pokeapi.data.repository.PokemonRepository
import com.example.pokeapi.domain.model.PokemonItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class PokemonDetailViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PokemonRepository(application)

    private val _uiState = MutableStateFlow<PokemonDetailUiState>(
        PokemonDetailUiState.Loading
    )
    val uiState: StateFlow<PokemonDetailUiState> = _uiState

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite

    fun loadPokemon(id: Int) {
        viewModelScope.launch {
            _uiState.value = PokemonDetailUiState.Loading
            try {
                val detail = repository.getPokemonDetail(id)
                _uiState.value = PokemonDetailUiState.Success(detail)
                _isFavorite.value = repository.isFavorite(id)
            } catch (e: Exception) {
                _uiState.value = PokemonDetailUiState.Error(
                    e.message ?: "Error desconocido"
                )
            }
        }
    }

    fun toggleFavorite() {
        val state = _uiState.value
        if (state is PokemonDetailUiState.Success) {
            val pokemon = state.pokemon
            viewModelScope.launch {
                repository.toggleFavorite(
                    PokemonItem(
                        id = pokemon.id,
                        name = pokemon.name,
                        imageUrl = pokemon.imageUrl,
                        types = pokemon.types
                    )
                )
                _isFavorite.value = repository.isFavorite(pokemon.id)
            }
        }
    }
}

package com.example.pokeapi.ui.screens.pokedex

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.pokeapi.data.repository.PokemonRepository
import com.example.pokeapi.domain.model.PokemonItem
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class PokedexViewModel(application: Application) : AndroidViewModel(application) {
    val repository = PokemonRepository(application)
    
    private val _uiState = MutableStateFlow<PokedexUiState>(PokedexUiState.Loading)
    val uiState: StateFlow<PokedexUiState> = _uiState

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _selectedType = MutableStateFlow<String?>(null)
    val selectedType: StateFlow<String?> = _selectedType

    private val _currentPage = MutableStateFlow(1)
    val currentPage: StateFlow<Int> = _currentPage

    private val _favorites = MutableStateFlow<Set<Int>>(emptySet())
    val favorites: StateFlow<Set<Int>> = _favorites

    val favoritesList: Flow<List<PokemonItem>> = repository.getFavorites()

    private val limit = 20
    private val totalPokemon = 151
    val totalPages = (totalPokemon + limit - 1) / limit

    init {
        observeFavorites()
        setupSearchAndFilter()
        loadPage(1)
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            repository.getFavorites().collectLatest { favList ->
                _favorites.value = favList.map { it.id }.toSet()
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun setupSearchAndFilter() {
        combine(_searchQuery.debounce(300), _selectedType) { query, type ->
            query to type
        }.onEach { (query, type) ->
            if (query.isNotBlank() || type != null) {
                applyFilter(query, type)
            } else {
                loadPage(_currentPage.value)
            }
        }.launchIn(viewModelScope)
    }

    fun loadPage(page: Int) {
        if (page < 1 || page > totalPages) return
        
        if (_searchQuery.value.isNotBlank() || _selectedType.value != null) return

        _currentPage.value = page
        val offset = (page - 1) * limit
        
        viewModelScope.launch {
            _uiState.value = PokedexUiState.Loading
            try {
                val pokemon = repository.getPokemonList(limit, offset)
                _uiState.value = PokedexUiState.Success(pokemon)
            } catch (e: Exception) {
                _uiState.value = PokedexUiState.Error(e.message ?: "Error de red")
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onTypeSelect(type: String?) {
        _selectedType.value = type
    }

    private fun applyFilter(query: String, type: String?) {
        viewModelScope.launch {
            _uiState.value = PokedexUiState.Loading
            try {
                val all = repository.getAllPokemonList(totalPokemon)
                val filtered = all.filter { pokemon ->
                    val matchesQuery = query.isBlank() || 
                            pokemon.name.contains(query, ignoreCase = true) || 
                            pokemon.id.toString() == query
                    
                    val matchesType = type == null || 
                            pokemon.types.any { it.equals(type, ignoreCase = true) }
                    
                    matchesQuery && matchesType
                }
                _uiState.value = PokedexUiState.Success(filtered)
            } catch (e: Exception) {
                _uiState.value = PokedexUiState.Error("Error al filtrar")
            }
        }
    }

    fun toggleFavorite(pokemon: PokemonItem) {
        viewModelScope.launch {
            repository.toggleFavorite(pokemon)
        }
    }

    fun retry() {
        if (_searchQuery.value.isBlank() && _selectedType.value == null) {
            loadPage(_currentPage.value)
        } else {
            applyFilter(_searchQuery.value, _selectedType.value)
        }
    }
}

package ua.kpi.comsys.polyglot.kotlin

import ua.kpi.comsys.polyglot.java.JavaProductRepository


fun JavaProductRepository.storeHeader(): String = "<< STORE: ${getStoreLocation()} >>"

package btpos.tf2.popfiledsl.itemattributesgenerator


import kotlin.collections.plus

sealed class Either<L, R> {
	val left: L?
		get() = (this as? Left)?.value
	
	val right: R?
		get() = (this as? Right)?.value
}

class Left<L, R>(val value: L) : Either<L, R>()
class Right<L, R>(val value: R) : Either<L, R>()


class CopyableStringIterator(val string: String, val currentIndex: Int) {
	data class NextChar(val char: Char, val nextIter: CopyableStringIterator)
	
	fun hasNext() = currentIndex < string.length
	
	fun next() = NextChar(string[currentIndex], CopyableStringIterator(string, currentIndex + 1))
	
	override fun toString(): String {
		return if (currentIndex in string.indices) string.substring(currentIndex) else ""
	}
	
	companion object {
		fun String.immutableIterator() = CopyableStringIterator(this, 0)
	}
}

fun interface Parser<T> {
	/**
	 * @return The item with the next part of the string to be parsed, or null if it failed to match.
	 */
	operator fun invoke(iter: CopyableStringIterator): Pair<T, CopyableStringIterator>?
	
	companion object {
		fun literal(c: Char) = LiteralParser(c)
		
		val empty: Parser<Nothing?> = Parser { iter ->
			null to iter
		}.named("λ")
		
		class LiteralParser(val literal: Char) : Parser<Char> {
			override fun invoke(iter: CopyableStringIterator): Pair<Char, CopyableStringIterator>? {
				if (!iter.hasNext())
					return null;
				val nextIter = iter.next()
				if (nextIter.char == literal)
					return literal to nextIter.nextIter;
				return null;
			}
			
			override fun toString(): String {
				return when (literal) {
					'-', '$', '|', '[', ']', '{', '}', '(', ')', '^' -> "\\$literal"
					else -> literal.toString()
				}
			}
		}
		
		class ThunkParser<T>(val deferred: () -> Parser<T>) : Parser<T> {
			override fun invoke(iter: CopyableStringIterator): Pair<T, CopyableStringIterator>? {
				return deferred()(iter)
			}
			
			override fun toString(): String {
				return deferred().toString()
			}
		}
		
		private data class OrParser_Either<T, U>(val x: Parser<T>, val y: Parser<U>) : Parser<Either<T, U>> {
			override fun invoke(iter: CopyableStringIterator): Pair<Either<T, U>, CopyableStringIterator>? {
				return x(iter)?.run { Left<T, U>(first) to second }
				       ?: y(iter)?.run { Right<T, U>(first) to second }
			}
			
			override fun toString(): String {
				return "(?:$x|$y)"
			}
		}
		
		private data class OrParser<T>(val x: Parser<T>, val y: Parser<T>) : Parser<T> {
			override fun invoke(iter: CopyableStringIterator): Pair<T, CopyableStringIterator>? {
				return x(iter) ?: y(iter)
			}
			
			override fun toString(): String {
				return "(?:$x|$y)"
			}
		}
		
		@JvmName("parserOrEither")
		fun <T, U> Parser<T>.or(other: Parser<U>) : Parser<Either<T, U>> {
			return OrParser_Either(this, other)
		}
		
		@JvmName("tOrDeferredU")
		fun <T, U> Parser<T>.or(deferred: () -> Parser<U>): Parser<Either<T, U>> {
			return Parser {
				this.or(deferred())(it)
			}
		}
		
		@JvmName("tOrDeferredT")
		fun <T> Parser<T>.or(deferred: () -> Parser<T>): Parser<T> {
			return Parser {
				this.or(deferred())(it)
			}
		}
		
		fun <T> Parser<T>.or(other: Parser<T>) : Parser<T> {
			return OrParser(this, other)
		}
		
		private data class MapParser<T, U>(val parser: Parser<T>, val mapper: (T) -> U) : Parser<U> {
			override fun invoke(iter: CopyableStringIterator): Pair<U, CopyableStringIterator>? {
				return parser(iter)?.run { mapper(first) to second }
			}
		}
		
		fun <T, U> Parser<T>.map(mapper: (T) -> U): Parser<U> {
			return MapParser(this, mapper)
		}
		
		private data class ThenParser<T, U, V>(val first: Parser<T>, val second: Parser<U>, val collector: (T, U) -> V) : Parser<V> {
			override fun invoke(iter: CopyableStringIterator): Pair<V, CopyableStringIterator>? {
				return first(iter)?.let { (item, next) ->
					second(next)?.let { (nextitem, after) ->
						collector(item, nextitem) to after
					}
				}
			}
			
			override fun toString(): String {
				return "(?:$first$second)"
			}
		}
		
		fun <T, U, V> Parser<T>.then(other: Parser<U>, collector: (T, U) -> V): Parser<V> {
			return ThenParser(this, other, collector)
		}
		
		@JvmName("thenString")
		fun Parser<String>.then(other: Parser<Char>): Parser<String> {
			return then(other) { i, j -> i + j }
		}
		
		private data class StarParser<T, COLL : Any, OUT>(val parser: Parser<T>, val makeList: () -> COLL, val append: COLL.(T) -> Unit, val after: COLL.() -> OUT) : Parser<OUT> {
			override fun invoke(iter: CopyableStringIterator): Pair<OUT, CopyableStringIterator>? {
				if (!iter.hasNext())
					return null;
				
				var currIter = iter
				val currItems = makeList()
				while (true) {
					val (item, iter) = parser(currIter) ?: break;
					currIter = iter
					currItems.append(item)
				}
				
				return currItems.after() to currIter;
			}
			
			override fun toString(): String {
				return "$parser*"
			}
		}
		
		@JvmName("starList")
		fun <T> Parser<T>.star(): Parser<List<T>> {
			return StarParser<T, MutableList<T>, List<T>>(this, { mutableListOf() }, { add(it) }, { this.toList() })
		}
		
		@JvmName("starString")
		fun Parser<Char>.star(): Parser<String> {
			return StarParser(this, { StringBuilder() }, StringBuilder::append, StringBuilder::toString)
		}
		
		@JvmName("tPlus")
		fun <T> Parser<T>.plus(): Parser<List<T>> {
			return this.map { listOf(it) }
				.then(this.star()) { i, j -> i + j }.named("$this+")
		}
		
		@JvmName("charPlus")
		fun Parser<Char>.plus(): Parser<String> {
			return this.map { StringBuilder().run { append(it) } }
				.then(this.star()) { i, j -> i.append(j) }
				.map { it.toString() }.named("$this+")
		}
		
		fun interface CharPredicate {
			fun test(char: Char): Boolean
		}
		
		private data class TakeWhileParser(val name: String, val predicate: CharPredicate) : Parser<String> {
			override fun invoke(iter: CopyableStringIterator): Pair<String, CopyableStringIterator>? {
				var prevIter = iter
				return buildString {
					while (prevIter.hasNext()) {
						val (nextChar, nextIter) = prevIter.next()
						if (!predicate.test(nextChar)) {
							break;
						}
						this.append(nextChar)
						prevIter = nextIter
					}
				}.let {
					if (it.isEmpty())
						null
					else
						it to prevIter
				}
			}
			
			override fun toString(): String {
				return "$$name"
			}
		}
		
		fun takeWhile(name: String, predicate: CharPredicate): Parser<String> {
			return TakeWhileParser(name, predicate)
		}
		
		val word = takeWhile("\\w+") { it.isLetterOrDigit() }
		
		fun <T> Parser<T>.parse(string: String): T? {
			return this.invoke(CopyableStringIterator(string, 0))?.first
		}
		
		class NamedParser<T>(val name: String, val parser: Parser<T>) : Parser<T> by parser {
			override fun toString(): String {
				return "$$name"
			}
		}
		
		fun <T> Parser<T>.named(name: String) = NamedParser(name, this)
	}
}

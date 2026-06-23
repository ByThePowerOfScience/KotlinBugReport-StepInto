package btpos.tf2.popfiledsl.itemattributesgenerator

import btpos.tf2.popfiledsl.itemattributesgenerator.CopyableStringIterator.Companion.immutableIterator
import btpos.tf2.popfiledsl.itemattributesgenerator.Parser.Companion.named

interface IFoo {
	operator fun invoke()
}
class FooImpl(): IFoo {
	override fun invoke() {
		println("Hello, world!")
	}
}

class Bar(val foo: IFoo) : IFoo by foo

fun main() {
	val myFoo = Bar(FooImpl())
	myFoo() // stepping into this works
	
	
	val parseString = "xyz"
	val myParser = Parser.literal('x').named("x parser")
	myParser(parseString.immutableIterator()) // stepping into this does not
}